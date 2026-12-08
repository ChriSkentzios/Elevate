package evaluation;

import evaluation.client.CentralClient;
import evaluation.client.CentralClient.BuildingConfig;
import evaluation.client.CentralException;
import evaluation.client.HttpCentralClient;
import evaluation.client.JdkHttpTransport;
import evaluation.model.PassengerRequest;
import evaluation.output.ConsoleReport;
import evaluation.output.CsvWriter;
import evaluation.output.JsonWriter;
import evaluation.run.RunResult;
import evaluation.run.ScenarioMismatchException;
import evaluation.run.ScenarioRunner;
import evaluation.run.Sleeper;
import evaluation.scenario.ScenarioFile;
import evaluation.scenario.ScenarioFileException;
import evaluation.scenario.ScenarioGenerator;
import evaluation.server.EventLog;
import evaluation.server.EventServer;
import java.io.IOException;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Command-line entry point of the evaluation system.
 *
 * <p>It expects the central system and the elevators to be running
 * already, the elevators started with
 * {@code --evaluation http://localhost:8070} so that they send their
 * events here too. It then:
 *
 * <ol>
 *   <li>listens for the elevators' events on {@code --port};
 *   <li>reads the building from the central system and checks it against
 *       {@code --floors} and {@code --elevators}, if given;
 *   <li>makes the scenario, from a profile and a seed or from a file;
 *   <li>runs it (see {@link ScenarioRunner});
 *   <li>writes the summary to the console, and the results to
 *       {@code PATH.csv} and {@code PATH.json}.
 * </ol>
 *
 * <p>Exit codes: 0 after a run, also with unfinished requests; 2 for a
 * wrong argument, a wrong scenario file or a scenario that does not fit
 * the building; 1 if the central system does not answer, the reset fails,
 * the port is taken or the result files cannot be written.
 */
public final class EvaluationMain {

  /** Exit code after a run. */
  static final int EXIT_OK = 0;

  /** Exit code when the system cannot be evaluated. */
  static final int EXIT_SYSTEM_ERROR = 1;

  /** Exit code for a wrong argument or scenario. */
  static final int EXIT_BAD_ARGUMENT = 2;

  /** Where result files go unless --output says otherwise. */
  static final String RESULTS_FOLDER = "results";

  private static final DateTimeFormatter FILE_TIME =
      DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

  private EvaluationMain() {
  }

  /**
   * What the program uses from the outside world. The tests pass one with
   * a fake central system, no server and a fake clock.
   */
  interface Environment {

    /**
     * The client of the central system.
     *
     * @param baseUrl Its address.
     * @return The client.
     */
    CentralClient central(String baseUrl);

    /**
     * Starts the event server.
     *
     * @param port The port.
     * @param log Where the events go.
     * @return Stops the server when closed.
     * @throws IOException If the port cannot be used.
     */
    AutoCloseable startServer(int port, EventLog log) throws IOException;

    /**
     * Where the time is read from.
     *
     * @return The clock.
     */
    Clock clock();

    /**
     * How to wait.
     *
     * @return The sleeper.
     */
    Sleeper sleeper();
  }

  /** The real environment: HTTP, the event server and the system clock. */
  private static final class RealEnvironment implements Environment {

    @Override
    public CentralClient central(final String baseUrl) {
      return new HttpCentralClient(baseUrl, new JdkHttpTransport());
    }

    @Override
    public AutoCloseable startServer(final int port, final EventLog log)
        throws IOException {
      final EventServer server = EventServer.start(port, log);
      return server::stop;
    }

    @Override
    public Clock clock() {
      return Clock.systemUTC();
    }

    @Override
    public Sleeper sleeper() {
      return Sleeper.THREAD;
    }
  }

  /**
   * Runs the evaluation and ends the process with its exit code.
   *
   * @param args The command-line arguments.
   */
  public static void main(final String[] args) {
    System.exit(run(args, System.out, System.err, new RealEnvironment()));
  }

  /**
   * Runs the evaluation. Everything {@link #main} does happens here,
   * except ending the process, so that the tests can check the exit code.
   *
   * @param args The command-line arguments.
   * @param out Where progress and results are written.
   * @param err Where errors are written.
   * @param env The outside world.
   * @return The exit code.
   */
  static int run(final String[] args, final PrintStream out,
                 final PrintStream err, final Environment env) {
    final EvaluationOptions options;
    final List<PassengerRequest> fileScenario;
    try {
      options = EvaluationOptions.parse(args);
      fileScenario = (options.scenarioFile() == null)
          ? null
          : readScenario(options.scenarioFile());
    } catch (final IllegalArgumentException e) {
      err.println("Error: " + e.getMessage());
      err.println(EvaluationOptions.usage());
      return EXIT_BAD_ARGUMENT;
    }

    final EventLog log = new EventLog();
    final AutoCloseable server;
    try {
      server = env.startServer(options.port(), log);
    } catch (final IOException e) {
      err.println("Error: cannot listen on port " + options.port() + " ("
          + e.getMessage() + "). Is another program using it? "
          + "Choose another with --port.");
      return EXIT_SYSTEM_ERROR;
    }
    out.println("Listening for elevator events on port " + options.port()
        + ". Start the elevators with --evaluation http://localhost:"
        + options.port() + ".");

    try {
      return evaluate(options, fileScenario, log, out, err, env);
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      err.println("Error: interrupted.");
      return EXIT_SYSTEM_ERROR;
    } finally {
      try {
        server.close();
      } catch (final Exception e) {
        err.println("Warning: the event server did not stop cleanly: " + e);
      }
    }
  }

  private static int evaluate(final EvaluationOptions options,
                              final List<PassengerRequest> fileScenario,
                              final EventLog log, final PrintStream out,
                              final PrintStream err, final Environment env)
      throws InterruptedException {
    final CentralClient central = env.central(options.central());
    final RunResult result;
    try {
      final BuildingConfig building = central.config();
      final String mismatch = mismatch(options, building);
      if (mismatch != null) {
        err.println("Error: " + mismatch);
        return EXIT_BAD_ARGUMENT;
      }
      final List<PassengerRequest> scenario = (fileScenario != null)
          ? fileScenario
          : ScenarioGenerator.generate(options.profile(), building.floors(),
              options.passengers(), options.intervalMs(), options.seed());
      final ScenarioRunner runner = new ScenarioRunner(central, log,
          env.clock(), env.sleeper(), out);
      result = runner.run(scenarioName(options), scenario, building,
          options.timeoutSeconds() * 1000);
    } catch (final CentralException e) {
      err.println("Error: " + e.getMessage());
      return EXIT_SYSTEM_ERROR;
    } catch (final ScenarioMismatchException e) {
      err.println("Error: " + e.getMessage());
      return EXIT_BAD_ARGUMENT;
    }

    ConsoleReport.write(result, out);
    final String base = outputBase(options, env.clock());
    try {
      writeFiles(result, base);
    } catch (final IOException e) {
      err.println("Error: cannot write the results to " + base + ": "
          + e.getMessage());
      return EXIT_SYSTEM_ERROR;
    }
    out.println("Results: " + base + ".csv, " + base + ".json");
    return EXIT_OK;
  }

  /**
   * Reads a scenario file; a problem with it is an argument error.
   */
  private static List<PassengerRequest> readScenario(final String file) {
    try {
      return ScenarioFile.read(Path.of(file));
    } catch (final ScenarioFileException e) {
      throw new IllegalArgumentException(
          "Scenario file " + file + ": " + e.getMessage(), e);
    } catch (final IOException | java.nio.file.InvalidPathException e) {
      throw new IllegalArgumentException("--scenario: \"" + file
          + "\" is not morning, evening, random or a readable file ("
          + e.getMessage() + ").", e);
    }
  }

  /** A difference between --floors/--elevators and the central system. */
  private static String mismatch(final EvaluationOptions options,
                                 final BuildingConfig building) {
    if (options.floors() != null && options.floors() != building.floors()) {
      return "--floors is " + options.floors() + ", but the central system "
          + "has " + building.floors() + " floors.";
    }
    if (options.elevators() != null
        && options.elevators() != building.elevators()) {
      return "--elevators is " + options.elevators() + ", but the central "
          + "system has " + building.elevators() + " elevators.";
    }
    return null;
  }

  private static String scenarioName(final EvaluationOptions options) {
    if (options.profile() == null) {
      return fileName(options.scenarioFile());
    }
    return options.profile().cliName() + " (seed " + options.seed() + ", "
        + options.passengers() + " passengers, one every "
        + options.intervalMs() + " ms)";
  }

  /**
   * The result files without extension: --output, without a .csv or
   * .json the user may have added, or results/&lt;scenario&gt;-&lt;time&gt;.
   */
  static String outputBase(final EvaluationOptions options,
                           final Clock clock) {
    if (options.output() != null) {
      final String given = options.output();
      final String lower = given.toLowerCase(Locale.ROOT);
      if (lower.endsWith(".csv") || lower.endsWith(".json")) {
        return given.substring(0, given.lastIndexOf('.'));
      }
      return given;
    }
    final String name = (options.profile() != null)
        ? options.profile().cliName()
        : stripExtension(fileName(options.scenarioFile()));
    return RESULTS_FOLDER + "/" + name + "-"
        + FILE_TIME.format(LocalDateTime.now(clock));
  }

  /** The last part of a path, e.g. my.csv of scenarios/my.csv. */
  private static String fileName(final String path) {
    final Path name = Path.of(path).getFileName();
    return (name == null) ? path : name.toString();
  }

  private static String stripExtension(final String fileName) {
    final int dot = fileName.lastIndexOf('.');
    return (dot > 0) ? fileName.substring(0, dot) : fileName;
  }

  private static void writeFiles(final RunResult result, final String base)
      throws IOException {
    final Path csv = Path.of(base + ".csv");
    final Path json = Path.of(base + ".json");
    final Path folder = csv.toAbsolutePath().getParent();
    if (folder != null) {
      Files.createDirectories(folder);
    }
    try (Writer writer = Files.newBufferedWriter(csv, StandardCharsets.UTF_8)) {
      CsvWriter.write(result, writer);
    }
    try (Writer writer = Files.newBufferedWriter(json,
        StandardCharsets.UTF_8)) {
      JsonWriter.write(result, writer);
    }
  }
}
