package elevators.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Command-line entry point.
 *
 * <pre>
 *   Usage: elevator-ui [--floor N] [--host H] [--port P]
 *                      [--floors C] [--elevators K]
 * </pre>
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

    private Main() {
    }

    /**
     * @param args Command-line arguments.
     */
    public static void main(final String[] args) {
        final CommandLineOptions options;
        try {
            options = CommandLineOptions.parse(args);
        } catch (final IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println(CommandLineOptions.usage());
            System.exit(2);
            return;
        }

        final BuildingConfiguration building =
            new BuildingConfiguration(GROUND_FLOOR, options.getFloorCount());

        if (!building.isValidFloor(options.getInstallationFloor())) {
            System.err.println("Error: installation floor "
                + options.getInstallationFloor()
                + " is outside the building (" + building.getLowestFloor()
                + " to " + building.getHighestFloor() + ").");
            System.exit(2);
            return;
        }

        // TODO(team): swap in a RestAssignmentService built from
        // options.getHost()/getPort() once the REST contract is agreed.
        final AssignmentService service =
            new MockAssignmentService(options.getElevatorCount());

        final BufferedReader reader = new BufferedReader(
            new InputStreamReader(System.in, StandardCharsets.UTF_8));
        final ConsoleUserInterface ui = new ConsoleUserInterface(
            options.getInstallationFloor(), building, service,
            reader, System.out);

        try {
            ui.run();
        } catch (final IOException e) {
            System.err.println("Error reading input: " + e.getMessage());
            System.exit(1);
        }
    }

    /** The settings the interface was started with. */
    static final class CommandLineOptions {

        private final int installationFloor;

        private final String host;

        private final int port;

        private final int floorCount;

        private final int elevatorCount;

        private CommandLineOptions(final int floor, final String hostName,
                                   final int portNumber, final int floors,
                                   final int elevators) {
            this.installationFloor = floor;
            this.host = hostName;
            this.port = portNumber;
            this.floorCount = floors;
            this.elevatorCount = elevators;
        }

        /**
         * @param args The raw arguments.
         * @return The parsed options.
         */
        static CommandLineOptions parse(final String[] args) {
            Integer floor = null;
            String hostName = DEFAULT_HOST;
            int portNumber = DEFAULT_PORT;
            int floors = DEFAULT_FLOOR_COUNT;
            int elevators = DEFAULT_ELEVATOR_COUNT;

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
                    default:
                        throw new IllegalArgumentException(
                            "Unknown argument: " + arg);
                }
            }

            final int resolvedFloor =
                (floor == null) ? DEFAULT_INSTALLATION_FLOOR : floor;
            return new CommandLineOptions(
                resolvedFloor, hostName, portNumber, floors, elevators);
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
         * @return A one-line usage hint.
         */
        static String usage() {
            return "Usage: elevator-ui [--floor N] [--host H] [--port P] "
                + "[--floors C] [--elevators K]";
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
    }
}
