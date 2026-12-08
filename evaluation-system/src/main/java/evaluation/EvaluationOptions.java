package evaluation;

import evaluation.client.HttpCentralClient;
import evaluation.scenario.TrafficProfile;
import evaluation.server.EventServer;

/**
 * The command-line options of the evaluation system, checked as they are
 * read: an unknown option, a missing value or a value out of range is an
 * {@link IllegalArgumentException} whose message is shown to the user,
 * and the program ends with exit code 2, as the other programs do.
 *
 * <pre>
 *   --central URL      central system (default http://localhost:8080)
 *   --port P           port of POST /events (default 8070)
 *   --scenario S       morning | evening | random | a CSV file
 *                      (default random)
 *   --passengers N     passengers of a generated scenario (default 20)
 *   --interval MS      ms between two arrivals (default 2000)
 *   --seed S           seed of a generated scenario (default 42)
 *   --timeout SEC      time limit after the last request (default 600)
 *   --output PATH      result files PATH.csv and PATH.json
 *                      (default results/&lt;scenario&gt;-&lt;date-time&gt;)
 *   --floors C         expected floors; checked against GET /config
 *   --elevators K      expected elevators; checked against GET /config
 * </pre>
 *
 * @param central The address of the central system.
 * @param port The port of the event server.
 * @param profile The traffic profile, or null if the scenario is a file.
 * @param scenarioFile The scenario file, or null for a generated one.
 * @param passengers How many passengers a generated scenario has.
 * @param intervalMs Time between two arrivals of a generated scenario.
 * @param seed The seed of a generated scenario.
 * @param timeoutSeconds The time limit after the last request.
 * @param output The result files without extension, or null for the
 *     default.
 * @param floors The expected number of floors, or null not to check.
 * @param elevators The expected number of elevators, or null not to
 *     check.
 */
public record EvaluationOptions(String central, int port,
                                TrafficProfile profile, String scenarioFile,
                                int passengers, long intervalMs, long seed,
                                long timeoutSeconds, String output,
                                Integer floors, Integer elevators) {

  /** Passengers of a generated scenario unless told otherwise. */
  public static final int DEFAULT_PASSENGERS = 20;

  /** Most passengers of a generated scenario. */
  public static final int MAX_PASSENGERS = 1000;

  /** Time between two arrivals unless told otherwise, in ms. */
  public static final long DEFAULT_INTERVAL_MS = 2000;

  /** Longest time between two arrivals: one hour. */
  public static final long MAX_INTERVAL_MS = 3_600_000;

  /** Seed unless told otherwise, so that two plain runs are the same. */
  public static final long DEFAULT_SEED = 42;

  /** Time limit after the last request unless told otherwise. */
  public static final long DEFAULT_TIMEOUT_SECONDS = 600;

  /** Longest time limit: one day. */
  public static final long MAX_TIMEOUT_SECONDS = 86_400;

  private static final int MIN_PORT = 1;

  private static final int MAX_PORT = 65535;

  private static final int MIN_FLOORS = 3;

  private static final int MAX_FLOORS = 200;

  private static final int MIN_ELEVATORS = 2;

  private static final int MAX_ELEVATORS = 20;

  /**
   * Reads the command-line arguments, using the defaults for those not
   * given.
   *
   * @param args The arguments.
   * @return The options.
   * @throws IllegalArgumentException If an argument is unknown, has no
   *     value or has a wrong value; the message says which.
   */
  public static EvaluationOptions parse(final String[] args) {
    String central = HttpCentralClient.DEFAULT_BASE_URL;
    int port = EventServer.DEFAULT_PORT;
    String scenario = TrafficProfile.RANDOM.cliName();
    Integer passengers = null;
    Long interval = null;
    Long seed = null;
    long timeout = DEFAULT_TIMEOUT_SECONDS;
    String output = null;
    Integer floors = null;
    Integer elevators = null;

    for (int i = 0; i < args.length; i++) {
      final String arg = args[i];
      switch (arg) {
        case "--central" ->
            central = HttpCentralClient.checkedBaseUrl(value(args, ++i));
        case "--port" ->
            port = (int) ranged(arg, value(args, ++i), MIN_PORT, MAX_PORT);
        case "--scenario" -> scenario = value(args, ++i);
        case "--passengers" -> passengers =
            (int) ranged(arg, value(args, ++i), 1, MAX_PASSENGERS);
        case "--interval" ->
            interval = ranged(arg, value(args, ++i), 0, MAX_INTERVAL_MS);
        case "--seed" -> seed = number(arg, value(args, ++i));
        case "--timeout" ->
            timeout = ranged(arg, value(args, ++i), 1, MAX_TIMEOUT_SECONDS);
        case "--output" -> output = value(args, ++i);
        case "--floors" -> floors =
            (int) ranged(arg, value(args, ++i), MIN_FLOORS, MAX_FLOORS);
        case "--elevators" -> elevators =
            (int) ranged(arg, value(args, ++i), MIN_ELEVATORS, MAX_ELEVATORS);
        default -> throw new IllegalArgumentException(
            "Unknown argument: " + arg);
      }
    }

    final TrafficProfile profile = TrafficProfile.fromCliName(scenario);
    if (profile == null) {
      if (scenario.isBlank()) {
        throw new IllegalArgumentException("--scenario needs a value.");
      }
      if (passengers != null || interval != null || seed != null) {
        throw new IllegalArgumentException("--passengers, --interval and "
            + "--seed are for morning, evening and random, not for a "
            + "scenario file.");
      }
    }
    return new EvaluationOptions(central, port, profile,
        (profile == null) ? scenario : null,
        (passengers == null) ? DEFAULT_PASSENGERS : passengers,
        (interval == null) ? DEFAULT_INTERVAL_MS : interval,
        (seed == null) ? DEFAULT_SEED : seed,
        timeout, output, floors, elevators);
  }

  /**
   * The usage text shown after an argument error.
   *
   * @return The usage lines.
   */
  public static String usage() {
    return "Usage: evaluation-system [--central URL] [--port P]\n"
        + "         [--scenario morning|evening|random|FILE.csv]\n"
        + "         [--passengers N] [--interval MS] [--seed S]\n"
        + "         [--timeout SECONDS] [--output PATH]\n"
        + "         [--floors C] [--elevators K]";
  }

  private static String value(final String[] args, final int index) {
    if (index >= args.length) {
      throw new IllegalArgumentException(
          "Missing value after " + args[index - 1] + ".");
    }
    return args[index];
  }

  private static long number(final String flag, final String value) {
    try {
      return Long.parseLong(value.strip());
    } catch (final NumberFormatException e) {
      throw new IllegalArgumentException(
          flag + " expects a whole number, got \"" + value + "\".");
    }
  }

  private static long ranged(final String flag, final String value,
                             final long min, final long max) {
    final long number = number(flag, value);
    if (number < min || number > max) {
      throw new IllegalArgumentException(flag + " must be between " + min
          + " and " + max + ", got " + number + ".");
    }
    return number;
  }
}
