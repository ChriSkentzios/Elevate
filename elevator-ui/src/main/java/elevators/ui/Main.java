package elevators.ui;

import java.awt.HeadlessException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/**
 * Command-line entry point.
 *
 * <pre>
 *   Usage: elevator-ui [--floor N] [--host H] [--port P]
 *                      [--floors C] [--elevators K] [--gui] [--mock]
 * </pre>
 *
 * <p>Assignments come from the central control system at --host and
 * --port, over REST. With --mock they come from the simulated service
 * instead, so the interface can be tried while the central system is not
 * running.
 *
 * <p>The dialogue runs in the console, or with --gui in a window.
 */
public final class Main {

  /** Ground floor plus two floors, i.e. floors 0..2. */
  private static final int DEFAULT_FLOOR_COUNT = 3;

  private static final int DEFAULT_ELEVATOR_COUNT = 2;

  /** Smallest number of elevators allowed by the specification. */
  private static final int MIN_ELEVATOR_COUNT = 2;

  /** Largest number of elevators allowed by the specification. */
  private static final int MAX_ELEVATOR_COUNT = 20;

  private static final String DEFAULT_HOST = "localhost";

  private static final int DEFAULT_PORT = 8080;

  private static final int MIN_PORT = 1;

  private static final int MAX_PORT = 65535;

  private static final int GROUND_FLOOR = 0;

  private static final int DEFAULT_INSTALLATION_FLOOR = 0;

  /** Exit code after a normal run. */
  private static final int EXIT_OK = 0;

  /**
   * Exit code when reading the user's input failed, or when --gui is given
   * and there is no screen to show the window on.
   */
  private static final int EXIT_READ_ERROR = 1;

  /** Exit code for an unknown, incomplete or out-of-range argument. */
  private static final int EXIT_BAD_ARGUMENT = 2;

  private Main() {
  }

  /**
   * Starts the interface on the standard streams and ends the process
   * with a non-zero exit code if it could not run to the end.
   *
   * @param args Command-line arguments.
   */
  public static void main(final String[] args) {
    final int exitCode = run(args, System.in, System.out, System.err);
    if (exitCode != EXIT_OK) {
      System.exit(exitCode);
    }
  }

  /**
   * Runs the interface on the given streams. Everything {@link #main}
   * does happens here, except ending the process, so that the unit tests
   * can call it with in-memory streams and check the exit code.
   *
   * @param args Command-line arguments.
   * @param in Where user input is read from.
   * @param out Where prompts and results are written.
   * @param err Where error messages are written.
   * @return The exit code: 0 after a normal run or once the window is
   *     open, 2 for a bad argument, 1 if reading the input failed or there
   *     is no screen for the window.
   */
  static int run(final String[] args, final InputStream in,
                 final PrintStream out, final PrintStream err) {
    return run(args, in, out, err, JdkHttpTransport::new);
  }

  /**
   * Runs the interface as {@link #run(String[], InputStream, PrintStream,
   * PrintStream)} does, but takes the HTTP transport of the REST service
   * from the given supplier, so that the unit tests can run the program
   * without --mock and still without a network.
   *
   * @param args Command-line arguments.
   * @param in Where user input is read from.
   * @param out Where prompts and results are written.
   * @param err Where error messages are written.
   * @param transports Gives the transport; asked only without --mock, so
   *     with --mock no HTTP client is created at all.
   * @return The exit code: 0 after a normal run or once the window is
   *     open, 2 for a bad argument, 1 if reading the input failed or there
   *     is no screen for the window.
   */
  static int run(final String[] args, final InputStream in,
                 final PrintStream out, final PrintStream err,
                 final Supplier<HttpTransport> transports) {
    return run(args, in, out, err, transports, SwingUserInterface::open);
  }

  /**
   * Runs the interface as {@link #run(String[], InputStream, PrintStream,
   * PrintStream, Supplier)} does, but opens the window of --gui through the
   * given launcher, so that the unit tests can run the program with --gui
   * and still without a screen.
   *
   * @param args Command-line arguments.
   * @param in Where user input is read from; not read with --gui.
   * @param out Where prompts and results are written; not used with --gui.
   * @param err Where error messages are written.
   * @param transports Gives the transport; asked only without --mock.
   * @param windows Opens the window; used only with --gui.
   * @return The exit code: 0 after a normal run or once the window is
   *     open, 2 for a bad argument, 1 if reading the input failed or there
   *     is no screen for the window.
   */
  static int run(final String[] args, final InputStream in,
                 final PrintStream out, final PrintStream err,
                 final Supplier<HttpTransport> transports,
                 final GuiLauncher windows) {
    final CommandLineOptions options;
    try {
      options = CommandLineOptions.parse(args);
    } catch (final IllegalArgumentException e) {
      err.println("Error: " + e.getMessage());
      err.println(CommandLineOptions.usage());
      return EXIT_BAD_ARGUMENT;
    }

    final BuildingConfiguration building =
        new BuildingConfiguration(GROUND_FLOOR, options.getFloorCount());

    if (!building.isValidFloor(options.getInstallationFloor())) {
      err.println("Error: installation floor "
          + options.getInstallationFloor()
          + " is outside the building (" + building.getLowestFloor()
          + " to " + building.getHighestFloor() + ").");
      return EXIT_BAD_ARGUMENT;
    }

    final AssignmentService service;
    try {
      service = createService(options, transports);
    } catch (final IllegalArgumentException e) {
      // A host the REST service cannot use, e.g. "a/b".
      err.println("Error: " + e.getMessage());
      err.println(CommandLineOptions.usage());
      return EXIT_BAD_ARGUMENT;
    }

    if (options.isGui()) {
      return openWindow(options, building, service, windows, err);
    }

    final BufferedReader reader = new BufferedReader(
        new InputStreamReader(in, StandardCharsets.UTF_8));
    final ConsoleUserInterface ui = new ConsoleUserInterface(
        options.getInstallationFloor(), building, service,
        reader, out, new ThreadSleeper());

    try {
      ui.run();
    } catch (final IOException e) {
      err.println("Error reading input: " + e.getMessage());
      return EXIT_READ_ERROR;
    }
    return EXIT_OK;
  }

  /**
   * Opens the window of --gui. The program then goes on in the window,
   * on the Swing event dispatch thread, until the window is closed.
   *
   * @return 0 once the window is open, 1 if there is no screen.
   */
  private static int openWindow(final CommandLineOptions options,
                                final BuildingConfiguration building,
                                final AssignmentService service,
                                final GuiLauncher windows,
                                final PrintStream err) {
    try {
      windows.open(options.getInstallationFloor(), building, service);
    } catch (final HeadlessException e) {
      err.println("Error: --gui needs a screen, and none is available.");
      return EXIT_READ_ERROR;
    }
    return EXIT_OK;
  }

  /**
   * Builds the service the console or the window gets its assignments
   * from.
   *
   * @param options The parsed arguments.
   * @param transports Gives the HTTP transport of the REST service.
   * @return The simulated service with --mock, the REST service otherwise.
   * @throws IllegalArgumentException If the host cannot be used.
   */
  private static AssignmentService createService(
      final CommandLineOptions options,
      final Supplier<HttpTransport> transports) {
    if (options.isMock()) {
      // Only the simulated service uses the elevator count; the central
      // system knows its own elevators.
      return new MockAssignmentService(options.getElevatorCount());
    }
    return new RestAssignmentService(
        options.getHost(), options.getPort(), transports.get());
  }

  /** The settings the interface was started with. */
  static final class CommandLineOptions {

    private final int installationFloor;

    private final String host;

    private final int port;

    private final int floorCount;

    private final int elevatorCount;

    /** True if the simulated service is used instead of the REST one. */
    private final boolean mock;

    /** True if the dialogue runs in a window instead of the console. */
    private final boolean gui;

    private CommandLineOptions(final int floor, final String hostName,
                               final int portNumber, final int floors,
                               final int elevators,
                               final boolean useMock,
                               final boolean useGui) {
      this.installationFloor = floor;
      this.host = hostName;
      this.port = portNumber;
      this.floorCount = floors;
      this.elevatorCount = elevators;
      this.mock = useMock;
      this.gui = useGui;
    }

    /**
     * Reads the command-line arguments, using defaults for those not
     * given.
     *
     * @param args The raw arguments.
     * @return The parsed options.
     */
    static CommandLineOptions parse(final String[] args) {
      Integer floor = null;
      String hostName = DEFAULT_HOST;
      int portNumber = DEFAULT_PORT;
      int floors = DEFAULT_FLOOR_COUNT;
      int elevators = DEFAULT_ELEVATOR_COUNT;
      boolean useMock = false;
      boolean useGui = false;

      for (int i = 0; i < args.length; i++) {
        final String arg = args[i];
        switch (arg) {
          case "--floor":
            floor = intValue(arg, nextValue(args, ++i));
            break;
          case "--host":
            hostName = nextValue(args, ++i);
            break;
          case "--port":
            portNumber = rangedValue(arg,
                nextValue(args, ++i), MIN_PORT, MAX_PORT);
            break;
          case "--floors":
            floors = rangedValue(arg, nextValue(args, ++i),
                BuildingConfiguration.MIN_FLOOR_COUNT,
                BuildingConfiguration.MAX_FLOOR_COUNT);
            break;
          case "--elevators":
            elevators = rangedValue(arg, nextValue(args, ++i),
                MIN_ELEVATOR_COUNT, MAX_ELEVATOR_COUNT);
            break;
          case "--mock":
            useMock = true;
            break;
          case "--gui":
            useGui = true;
            break;
          default:
            throw new IllegalArgumentException(
                "Unknown argument: " + arg);
        }
      }

      final int resolvedFloor =
          (floor == null) ? DEFAULT_INSTALLATION_FLOOR : floor;
      return new CommandLineOptions(resolvedFloor, hostName, portNumber,
          floors, elevators, useMock, useGui);
    }

    private static String nextValue(final String[] args,
                                    final int index) {
      if (index >= args.length) {
        throw new IllegalArgumentException(
            "Missing value after " + args[index - 1] + ".");
      }
      return args[index];
    }

    private static int intValue(final String flag, final String value) {
      try {
        return Integer.parseInt(value);
      } catch (final NumberFormatException e) {
        throw new IllegalArgumentException(
            flag + " expects a whole number, got \"" + value + "\".");
      }
    }

    /**
     * Parses a whole number and rejects it while the arguments are
     * read, so a bad value is reported as an argument error.
     *
     * @param flag The argument name, used in the error message.
     * @param value The text given for the argument.
     * @param min The smallest accepted value.
     * @param max The largest accepted value.
     * @return The parsed number, between min and max inclusive.
     */
    private static int rangedValue(final String flag,
                                   final String value,
                                   final int min, final int max) {
      final int number = intValue(flag, value);
      if (number < min || number > max) {
        throw new IllegalArgumentException(
            flag + " must be between " + min + " and " + max
            + ", got " + number + ".");
      }
      return number;
    }

    /**
     * Returns the usage line shown after an argument error.
     *
     * @return A one-line usage hint.
     */
    static String usage() {
      return "Usage: elevator-ui [--floor N] [--host H] [--port P] "
          + "[--floors C] [--elevators K] [--gui] [--mock]";
    }

    int getInstallationFloor() {
      return installationFloor;
    }

    String getHost() {
      return host;
    }

    int getPort() {
      return port;
    }

    int getFloorCount() {
      return floorCount;
    }

    int getElevatorCount() {
      return elevatorCount;
    }

    boolean isMock() {
      return mock;
    }

    boolean isGui() {
      return gui;
    }
  }
}
