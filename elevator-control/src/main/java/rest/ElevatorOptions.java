package rest;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

// Τα ορίσματα εκκίνησης ενός ανελκυστήρα. Τα --floors και --port έχουν το
// ίδιο νόημα με της διεπαφής χρήστη και του κεντρικού.
public final class ElevatorOptions {

    public static final String USAGE =
            "Usage: elevator-control [--elevator X] [--floors C]"
                    + " [--port P] [--central URL]";

    // Όρια του μαθήματος: 3 έως 200 όροφοι, αριθμημένοι από το 0.
    public static final int MIN_FLOORS = 3;
    public static final int MAX_FLOORS = 200;

    public static final String DEFAULT_ELEVATOR = "A";
    public static final int DEFAULT_FLOORS = 3;
    public static final String DEFAULT_CENTRAL = "http://localhost:8080";

    // Ο A ακούει στη 8081, ο B στη 8082, ... (σύμβαση REST, «Θύρες»).
    private static final int FIRST_ELEVATOR_PORT = 8081;

    private final String elevator;
    private final int floors;
    private final int port;
    private final String central;

    private ElevatorOptions(String elevator, int floors, int port,
                            String central) {
        this.elevator = elevator;
        this.floors = floors;
        this.port = port;
        this.central = central;
    }

    // Διαβάζει τα ορίσματα. IllegalArgumentException με μήνυμα για τον
    // χρήστη, αν κάτι είναι λάθος.
    public static ElevatorOptions parse(String[] args) {
        String elevator = DEFAULT_ELEVATOR;
        int floors = DEFAULT_FLOORS;
        Integer port = null;
        String central = DEFAULT_CENTRAL;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--elevator":
                    elevator = letter(arg, nextValue(args, ++i));
                    break;
                case "--floors":
                    floors = rangedValue(arg, nextValue(args, ++i),
                            MIN_FLOORS, MAX_FLOORS);
                    break;
                case "--port":
                    port = rangedValue(arg, nextValue(args, ++i), 1, 65535);
                    break;
                case "--central":
                    central = httpAddress(arg, nextValue(args, ++i));
                    break;
                default:
                    throw new IllegalArgumentException(
                            "Unknown argument: " + arg);
            }
        }

        // Χωρίς --port, η θύρα βγαίνει από το γράμμα.
        if (port == null) {
            port = FIRST_ELEVATOR_PORT + (elevator.charAt(0) - 'A');
        }

        return new ElevatorOptions(elevator, floors, port, central);
    }

    public String getElevator() {
        return elevator;
    }

    // Πλήθος ορόφων: ο ανελκυστήρας πηγαίνει από το 0 έως το floors - 1.
    public int getFloors() {
        return floors;
    }

    public int getPort() {
        return port;
    }

    // Η διεύθυνση του κεντρικού, χωρίς «/» στο τέλος.
    public String getCentral() {
        return central;
    }

    private static String nextValue(String[] args, int index) {
        if (index >= args.length) {
            throw new IllegalArgumentException(
                    "Missing value after " + args[index - 1] + ".");
        }
        return args[index];
    }

    private static int rangedValue(String flag, String value,
                                   int min, int max) {
        int number;
        try {
            number = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    flag + " expects a whole number, got \"" + value + "\".");
        }
        if (number < min || number > max) {
            throw new IllegalArgumentException(
                    flag + " must be between " + min + " and " + max
                            + ", got " + number + ".");
        }
        return number;
    }

    // Ένα γράμμα από A έως T (έως 20 ανελκυστήρες), πεζό ή κεφαλαίο.
    private static String letter(String flag, String value) {
        String upper = value.toUpperCase(Locale.ROOT);
        if (!upper.matches("[A-T]")) {
            throw new IllegalArgumentException(
                    flag + " must be a letter from A to T, got \""
                            + value + "\".");
        }
        return upper;
    }

    // Διεύθυνση http:// ή https:// με όνομα υπολογιστή.
    private static String httpAddress(String flag, String value) {
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            uri = null;
        }
        if (uri == null || uri.getHost() == null
                || !("http".equals(uri.getScheme())
                || "https".equals(uri.getScheme()))) {
            throw new IllegalArgumentException(
                    flag + " must be an address like http://localhost:8080,"
                            + " got \"" + value + "\".");
        }
        return value.endsWith("/")
                ? value.substring(0, value.length() - 1)
                : value;
    }
}
