package central;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class CentralCostRestServer {

    static final String USAGE = "Usage: java -jar central-control-1.0-SNAPSHOT.jar"
            + " [--floors C] [--elevators K] [--port P]";

    public static void main(String[] args) throws IOException {
        Options options;
        try {
            options = Options.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println(USAGE);
            System.exit(2);
            return;
        }

        int port = options.port;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // Ένα κοινό αντικείμενο για τα αιτήματα και τα γεγονότα των ανελκυστήρων.
        RequestService service = new RequestService(options.elevators, options.floors);

        server.createContext("/requests", new RequestsHandler(service));
        server.createContext("/events", new EventsHandler(service));
        server.createContext("/config", new ConfigHandler(options.floors, options.elevators));
        server.createContext("/elevators", new ElevatorsHandler());
        server.createContext("/reset", new ResetHandler());

        server.setExecutor(null);
        server.start();

        System.out.println("Το κεντρικό σύστημα (REST Server) ξεκίνησε επιτυχώς στην πόρτα " + port);
        System.out.println("Floors 0-" + (options.floors - 1) + ", elevators A-"
                + RequestService.elevatorName(options.elevators - 1) + ", port " + port + ".");
    }

    // Τα ορίσματα εκκίνησης, με τα ίδια ονόματα που έχει και η διεπαφή χρήστη.
    static final class Options {
        static final int DEFAULT_PORT = 8080;

        final int floors;
        final int elevators;
        final int port;

        private Options(int floors, int elevators, int port) {
            this.floors = floors;
            this.elevators = elevators;
            this.port = port;
        }

        // IllegalArgumentException με το μήνυμα για τον χρήστη, αν κάτι είναι λάθος.
        static Options parse(String[] args) {
            int floors = ElevatorAlgorithm.DEFAULT_FLOOR_COUNT;
            int elevators = ElevatorAlgorithm.DEFAULT_ELEVATOR_COUNT;
            int port = DEFAULT_PORT;

            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--floors":
                        floors = rangedValue(arg, nextValue(args, ++i),
                                ElevatorAlgorithm.MIN_FLOORS, ElevatorAlgorithm.MAX_FLOORS);
                        break;
                    case "--elevators":
                        elevators = rangedValue(arg, nextValue(args, ++i),
                                ElevatorAlgorithm.MIN_ELEVATORS, ElevatorAlgorithm.MAX_ELEVATORS);
                        break;
                    case "--port":
                        port = rangedValue(arg, nextValue(args, ++i), 1, 65535);
                        break;
                    default:
                        throw new IllegalArgumentException("Unknown argument: " + arg);
                }
            }

            return new Options(floors, elevators, port);
        }

        private static String nextValue(String[] args, int index) {
            if (index >= args.length) {
                throw new IllegalArgumentException("Missing value after " + args[index - 1] + ".");
            }
            return args[index];
        }

        private static int rangedValue(String flag, String value, int min, int max) {
            int number;
            try {
                number = Integer.parseInt(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        flag + " expects a whole number, got \"" + value + "\".");
            }
            if (number < min || number > max) {
                throw new IllegalArgumentException(
                        flag + " must be between " + min + " and " + max + ", got " + number + ".");
            }
            return number;
        }
    }

    static class RequestRecord {
        final int requestId;
        final int startFloor;
        final int destinationFloor;
        String status;
        String elevator;

        RequestRecord(int requestId, int startFloor, int destinationFloor, String status, String elevator) {
            this.requestId = requestId;
            this.startFloor = startFloor;
            this.destinationFloor = destinationFloor;
            this.status = status;
            this.elevator = elevator;
        }

        String toJson() {
            String elevatorJson = (elevator == null) ? "null" : "\"" + elevator + "\"";
            // Το id στέλνεται ως κείμενο ("1"), όπως το χρησιμοποιούν όλα τα υποσυστήματα.
            return "{"
                    + "\"requestId\": \"" + requestId + "\", "
                    + "\"status\": \"" + status + "\", "
                    + "\"elevator\": " + elevatorJson
                    + "}";
        }
    }

    // Τα αιτήματα και η ανάθεσή τους μέσω του αλγορίθμου, χωρίς HTTP, ώστε
    // να ελέγχονται με tests. Ένα κοινό αντικείμενο για όλους τους handlers.
    static class RequestService {
        private final ElevatorAlgorithm algorithm;
        private final AtomicInteger requestIdCounter = new AtomicInteger(1);
        private final Map<Integer, RequestRecord> requestsStore = new ConcurrentHashMap<>();

        RequestService() {
            this(ElevatorAlgorithm.DEFAULT_ELEVATOR_COUNT, ElevatorAlgorithm.DEFAULT_FLOOR_COUNT);
        }

        // Κτίριο με elevatorCount ανελκυστήρες (2-20) και floorCount ορόφους (3-200).
        RequestService(int elevatorCount, int floorCount) {
            algorithm = new ElevatorAlgorithm(elevatorCount, floorCount);

            // Η διαθεσιμότητα πρέπει να ξέρει τους ίδιους ανελκυστήρες με τον αλγόριθμο.
            ElevatorAvailability.configure(elevatorCount);

            // Μέχρι να στέλνει ο έλεγχος ανελκυστήρα την πραγματική του
            // κατάσταση, κάθε ανελκυστήρας θεωρείται ακίνητος στον όροφο 0,
            // όπως ξεκινά. Χωρίς αυτό ο αλγόριθμος δεν τους επιλέγει ποτέ.
            for (int i = 0; i < algorithm.getElevatorCount(); i++) {
                applyAssignments(algorithm.updateElevatorState(i, 0,
                        ElevatorAlgorithm.Elevator.Direction.IDLE,
                        ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE));
            }
        }

        int getFloorCount() {
            return algorithm.getFloorCount();
        }

        // Νέο αίτημα: ASSIGNED με το γράμμα του ανελκυστήρα αν βρέθηκε,
        // αλλιώς WAITING. IllegalStateException αν η ουρά είναι γεμάτη.
        synchronized RequestRecord newRequest(int startFloor, int destinationFloor) {
            int requestId = requestIdCounter.getAndIncrement();
            List<ElevatorAlgorithm.Assignment> assignments =
                    algorithm.requestElevator(startFloor, destinationFloor, requestId);

            RequestRecord record = new RequestRecord(requestId, startFloor, destinationFloor, "WAITING", null);
            requestsStore.put(requestId, record);

            // Μπορεί να περιέχει και αιτήματα που περίμεναν πριν από αυτό.
            applyAssignments(assignments);
            return record;
        }

        synchronized RequestRecord get(int requestId) {
            return requestsStore.get(requestId);
        }

        // Το JSON ενός αιτήματος, ή null αν δεν υπάρχει.
        synchronized String requestJson(int requestId) {
            RequestRecord record = requestsStore.get(requestId);
            return (record == null) ? null : record.toJson();
        }

        synchronized String allRequestsJson() {
            List<String> items = new ArrayList<>();
            for (RequestRecord record : requestsStore.values()) {
                items.add(record.toJson());
            }
            return "[" + String.join(", ", items) + "]";
        }

        // Γεγονός από ανελκυστήρα. Επιστρέφει τον λόγο της άρνησης, ή null.
        synchronized String handleEvent(String elevatorName, String event) {
            int elevator = elevatorIndex(elevatorName);
            if (elevator < 0) {
                return "Unknown elevator.";
            }
            if ("DROPPED_OFF".equals(event)) {
                // Ο επιβάτης βγήκε: ελευθερώνεται μία θέση και ο αλγόριθμος
                // αναθέτει, με τη σειρά, όσα αιτήματα περιμένουν.
                applyAssignments(algorithm.passengerExited(elevator));
                return null;
            }
            if ("PICKED_UP".equals(event) || "IDLE".equals(event)) {
                // Γίνονται δεκτά· δεν αλλάζουν ακόμα τίποτα στην ανάθεση.
                return null;
            }
            return "Unknown event.";
        }

        // Γράμμα -> θέση (A -> 0, B -> 1, ...), ή -1 αν δεν υπάρχει.
        private int elevatorIndex(String elevatorName) {
            if (elevatorName == null || elevatorName.length() != 1) {
                return -1;
            }
            int index = elevatorName.charAt(0) - 'A';
            return (index >= 0 && index < algorithm.getElevatorCount()) ? index : -1;
        }

        // Θέση -> γράμμα (0 -> A, 1 -> B, ...).
        static String elevatorName(int index) {
            return String.valueOf((char) ('A' + index));
        }

        private void applyAssignments(List<ElevatorAlgorithm.Assignment> assignments) {
            for (ElevatorAlgorithm.Assignment assignment : assignments) {
                RequestRecord record = requestsStore.get(assignment.getRequestId());
                if (record != null) {
                    record.status = "ASSIGNED";
                    record.elevator = elevatorName(assignment.getElevator());
                }
            }
        }
    }

    // POST /requests, GET /requests, GET /requests/{id}
    static class RequestsHandler implements HttpHandler {
        private final RequestService service;

        RequestsHandler(RequestService service) {
            this.service = service;
        }

        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if ("POST".equals(method)) {
                String body = readBody(exchange);
                Integer startFloor = extractInt(body, "startFloor");
                Integer destinationFloor = extractInt(body, "destinationFloor");

                // Λάθος αίτημα: 400 με τον λόγο, πριν πάρει id ή μπει στην ουρά.
                String error = validateFloors(startFloor, destinationFloor, service.getFloorCount());
                if (error != null) {
                    sendError(exchange, 400, error);
                    return;
                }

                // Η ανάθεση γίνεται από τον αλγόριθμο του κεντρικού.
                RequestRecord record;
                try {
                    record = service.newRequest(startFloor, destinationFloor);
                } catch (IllegalStateException e) {
                    // Γεμάτη ουρά: προσωρινό πρόβλημα του συστήματος, όχι λάθος του χρήστη.
                    sendError(exchange, 503, "The waiting queue is full.");
                    return;
                }

                sendJsonResponse(exchange, 200, service.requestJson(record.requestId));

            } else if ("GET".equals(method)) {
                if (path.matches("^/requests/\\d+$")) {
                    int id;
                    try {
                        id = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
                    } catch (NumberFormatException e) {
                        // Αριθμός που δεν χωρά σε int: τέτοιο αίτημα δεν υπάρχει.
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    String json = service.requestJson(id);
                    if (json == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    sendJsonResponse(exchange, 200, json);
                } else {
                    sendJsonResponse(exchange, 200, service.allRequestsJson());
                }
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // POST /events: γεγονότα από τους ανελκυστήρες, π.χ.
    // {"elevator": "A", "event": "DROPPED_OFF", "requestId": "1"}.
    // Ακολουθεί την πρόταση της σύμβασης REST (docs/rest-api.md, ενότητα 6).
    static class EventsHandler implements HttpHandler {
        private final RequestService service;

        EventsHandler(RequestService service) {
            this.service = service;
        }

        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            String body = readBody(exchange);
            String error = service.handleEvent(
                    extractString(body, "elevator"), extractString(body, "event"));
            if (error != null) {
                sendError(exchange, 400, error);
                return;
            }

            exchange.sendResponseHeaders(200, -1);
        }
    }

    // GET /config
    static class ConfigHandler implements HttpHandler {
        private final int floors;
        private final int elevators;

        ConfigHandler(int floors, int elevators) {
            this.floors = floors;
            this.elevators = elevators;
        }

        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equals(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 200, configJson(floors, elevators));
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // GET /elevators & POST /elevators
    static class ElevatorsHandler implements HttpHandler {
        private volatile String lastElevatorsJson = "["
                + "{\"id\": \"A\", \"floor\": 1, \"free\": true}, "
                + "{\"id\": \"B\", \"floor\": 5, \"free\": false}"
                + "]";

        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            if ("GET".equals(method)) {
                sendJsonResponse(exchange, 200, lastElevatorsJson);
            } else if ("POST".equals(method)) {
                String body = readBody(exchange).trim();
                if (!body.isEmpty()) {
                    lastElevatorsJson = body;
                }
                sendJsonResponse(exchange, 200, "{\"status\": \"ELEVATORS_UPDATED\"}");
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // POST /reset
    static class ResetHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equals(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 200, "{\"status\": \"RESET_SUCCESS\"}");
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // Διαβάζει έναν ακέραιο από το JSON. Επιστρέφει null αν το πεδίο λείπει,
    // δεν είναι ακέραιος (π.χ. "2" ή 2.5) ή δεν χωρά σε int.
    static Integer extractInt(String json, String key) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        String pattern = "\"" + key + "\"\\s*:\\s*(-?\\d+)(?![\\d.eE])";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // Το κτίριο που εξυπηρετεί αυτό το κεντρικό, και τα όρια του μαθήματος.
    static String configJson(int floors, int elevators) {
        return "{\"floors\": " + floors + ", \"elevators\": " + elevators
                + ", \"minFloors\": " + ElevatorAlgorithm.MIN_FLOORS
                + ", \"maxFloors\": " + ElevatorAlgorithm.MAX_FLOORS
                + ", \"minElevators\": " + ElevatorAlgorithm.MIN_ELEVATORS
                + ", \"maxElevators\": " + ElevatorAlgorithm.MAX_ELEVATORS + "}";
    }

    // Διαβάζει ένα πεδίο κειμένου από το JSON, ή null αν λείπει ή δεν είναι κείμενο.
    static String extractString(String json, String key) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        String pattern = "\"" + key + "\"\\s*:\\s*\"([^\"]*)\"";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(pattern).matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    // Ελέγχει τους ορόφους ενός νέου αιτήματος, για κτίριο με floorCount
    // ορόφους (0 έως floorCount - 1). Επιστρέφει τον λόγο της άρνησης, για
    // τον χρήστη, ή null αν το αίτημα είναι σωστό.
    static String validateFloors(Integer startFloor, Integer destinationFloor, int floorCount) {
        if (startFloor == null) {
            return "startFloor is missing or is not a whole number.";
        }
        if (destinationFloor == null) {
            return "destinationFloor is missing or is not a whole number.";
        }
        if (startFloor < 0) {
            return "Floor " + startFloor + " does not exist.";
        }
        if (destinationFloor < 0) {
            return "Floor " + destinationFloor + " does not exist.";
        }
        if (startFloor >= floorCount) {
            return "Floor " + startFloor + " does not exist.";
        }
        if (destinationFloor >= floorCount) {
            return "Floor " + destinationFloor + " does not exist.";
        }
        if (startFloor.equals(destinationFloor)) {
            return "Start floor and destination floor must differ.";
        }
        return null;
    }

    // Στέλνει σφάλμα με σώμα {"error": "..."}. Τα μηνύματα δεν περιέχουν
    // εισαγωγικά, οπότε δεν χρειάζονται escaping.
    private static void sendError(HttpExchange exchange, int statusCode, String message) throws IOException {
        sendJsonResponse(exchange, statusCode, "{\"error\": \"" + message + "\"}");
    }

    private static void sendJsonResponse(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
