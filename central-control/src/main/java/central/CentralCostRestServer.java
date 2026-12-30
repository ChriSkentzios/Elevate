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
            + " [--floors C] [--elevators K] [--port P]"
            + " [--elevator-host H] [--elevator-port Q]";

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

        // Οι αναθέσεις φεύγουν προς τους ανελκυστήρες από δικά τους νήματα.
        AssignmentDispatcher dispatcher = new AssignmentDispatcher(
                options.elevatorHost, options.elevatorPort, options.elevators,
                new JdkAssignmentTransport(), Thread::sleep);

        // Ένα κοινό αντικείμενο για τα αιτήματα και τα γεγονότα των ανελκυστήρων.
        RequestService service = new RequestService(options.elevators, options.floors, dispatcher);
        dispatcher.start(service::dispatchFailed);

        // Η θέση και οι στάσεις κάθε ανελκυστήρα, από το GET /status του.
        JdkAssignmentTransport statusTransport = new JdkAssignmentTransport();
        new StatusPoller(options.elevatorHost, options.elevatorPort, options.elevators,
                statusTransport::get, Thread::sleep, service::statusReceived,
                service::statusMissing).start();

        server.createContext("/requests", new RequestsHandler(service));
        server.createContext("/events", new EventsHandler(service));
        server.createContext("/config", new ConfigHandler(options.floors, options.elevators));
        server.createContext("/elevators", new ElevatorsHandler(service));
        server.createContext("/reset", new ResetHandler(service));

        server.setExecutor(null);
        server.start();

        System.out.println("Το κεντρικό σύστημα (REST Server) ξεκίνησε επιτυχώς στην πόρτα " + port);
        System.out.println("Floors 0-" + (options.floors - 1) + ", elevators A-"
                + RequestService.elevatorName(options.elevators - 1) + ", port " + port + ".");
        System.out.println("Assignments go to http://" + options.elevatorHost + ":"
                + options.elevatorPort + "/assignments (elevator A) and the next ports.");
    }

    // Τα ορίσματα εκκίνησης, με τα ίδια ονόματα που έχει και η διεπαφή χρήστη.
    static final class Options {
        static final int DEFAULT_PORT = 8080;
        static final String DEFAULT_ELEVATOR_HOST = "localhost";
        // Η θύρα του ανελκυστήρα A· ο B ακούει στην επόμενη, κ.ο.κ.
        static final int DEFAULT_ELEVATOR_PORT = 8081;

        final int floors;
        final int elevators;
        final int port;
        final String elevatorHost;
        final int elevatorPort;

        private Options(int floors, int elevators, int port, String elevatorHost, int elevatorPort) {
            this.floors = floors;
            this.elevators = elevators;
            this.port = port;
            this.elevatorHost = elevatorHost;
            this.elevatorPort = elevatorPort;
        }

        // IllegalArgumentException με το μήνυμα για τον χρήστη, αν κάτι είναι λάθος.
        static Options parse(String[] args) {
            int floors = ElevatorAlgorithm.DEFAULT_FLOOR_COUNT;
            int elevators = ElevatorAlgorithm.DEFAULT_ELEVATOR_COUNT;
            int port = DEFAULT_PORT;
            String elevatorHost = DEFAULT_ELEVATOR_HOST;
            int elevatorPort = DEFAULT_ELEVATOR_PORT;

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
                    case "--elevator-host":
                        elevatorHost = nextValue(args, ++i).trim();
                        if (elevatorHost.isEmpty() || elevatorHost.contains("/")
                                || elevatorHost.contains(" ")) {
                            throw new IllegalArgumentException(
                                    "--elevator-host expects a host name such as localhost.");
                        }
                        break;
                    case "--elevator-port":
                        elevatorPort = rangedValue(arg, nextValue(args, ++i), 1, 65535);
                        break;
                    default:
                        throw new IllegalArgumentException("Unknown argument: " + arg);
                }
            }

            // Κάθε ανελκυστήρας χρειάζεται τη δική του θύρα (A, B, ...).
            int lastElevatorPort = elevatorPort + elevators - 1;
            if (lastElevatorPort > 65535) {
                throw new IllegalArgumentException("--elevator-port " + elevatorPort + " leaves no port for elevator "
                        + RequestService.elevatorName(elevators - 1) + ".");
            }
            if (DEFAULT_ELEVATOR_HOST.equals(elevatorHost)
                    && port >= elevatorPort && port <= lastElevatorPort) {
                throw new IllegalArgumentException("--port " + port + " is the port of elevator "
                        + RequestService.elevatorName(port - elevatorPort) + ".");
            }

            return new Options(floors, elevators, port, elevatorHost, elevatorPort);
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
        // Η ανάθεση που στάλθηκε στον ανελκυστήρα, για να αναγνωρίζεται η
        // αποτυχία της ακόμα και μετά από POST /reset.
        Dispatcher.Assignment sent;
        // Η θέση που κρατήθηκε για το αίτημα ελευθερώθηκε (DROPPED_OFF ή
        // αποτυχία αποστολής). Δεν φαίνεται στο JSON· μόνο για το κεντρικό.
        boolean seatReleased;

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
        private final int elevatorCount;
        private final int floorCount;
        private final Dispatcher dispatcher;
        // Νέος σε κάθε POST /reset, γι' αυτό δεν είναι final.
        private ElevatorAlgorithm algorithm;
        private final AtomicInteger requestIdCounter = new AtomicInteger(1);
        private final Map<Integer, RequestRecord> requestsStore = new ConcurrentHashMap<>();

        RequestService() {
            this(ElevatorAlgorithm.DEFAULT_ELEVATOR_COUNT, ElevatorAlgorithm.DEFAULT_FLOOR_COUNT);
        }

        // Χωρίς αποστολή αναθέσεων· για όσα tests δεν ασχολούνται με αυτήν.
        RequestService(int elevatorCount, int floorCount) {
            this(elevatorCount, floorCount, Dispatcher.NONE);
        }

        // Κτίριο με elevatorCount ανελκυστήρες (2-20) και floorCount ορόφους
        // (3-200). Κάθε νέα ανάθεση δίνεται στον dispatcher.
        RequestService(int elevatorCount, int floorCount, Dispatcher dispatcher) {
            this.elevatorCount = elevatorCount;
            this.floorCount = floorCount;
            this.dispatcher = dispatcher;
            startFresh();
        }

        // Άδειο κτίριο: κανένα αίτημα, άδεια ουρά, άδειοι ανελκυστήρες στον όροφο 0.
        private void startFresh() {
            requestsStore.clear();
            requestIdCounter.set(1);
            WaitingQueue.clear();

            // Η διαθεσιμότητα πρέπει να ξέρει τους ίδιους ανελκυστήρες με τον αλγόριθμο.
            ElevatorAvailability.configure(elevatorCount);
            algorithm = new ElevatorAlgorithm(elevatorCount, floorCount);

            // Κάθε ανελκυστήρας ξεκινά ακίνητος στον όροφο 0, μέχρι να
            // στείλει το πρώτο του γεγονός. Χωρίς αυτό ο αλγόριθμος δεν
            // τους επιλέγει ποτέ.
            for (int i = 0; i < elevatorCount; i++) {
                applyAssignments(algorithm.updateElevatorState(i, 0,
                        ElevatorAlgorithm.Elevator.Direction.IDLE,
                        ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE));
            }
        }

        // POST /reset: όλα από την αρχή, και πετιούνται όσες αναθέσεις δεν
        // έχουν σταλεί ακόμα. Ζητά reset και από τους ανελκυστήρες, ώστε να
        // ξεχάσουν τα παλιά ids, και επιστρέφει όσους δεν το δέχτηκαν. Το
        // κεντρικό ξεκινά από την αρχή σε κάθε περίπτωση.
        synchronized List<String> reset() {
            dispatcher.clear();
            List<String> notReset = dispatcher.resetElevators();
            startFresh();
            return notReset;
        }

        int getFloorCount() {
            return floorCount;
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

        // Γεγονός από ανελκυστήρα (σύμβαση REST, ενότητα 6). Επιστρέφει τον
        // λόγο της άρνησης, ή null.
        //  - Κάθε γεγονός λέει πού βρίσκεται ο ανελκυστήρας. Ανάμεσα στις
        //    στάσεις τη θέση του τη δίνει το GET /status (StatusPoller).
        //  - PICKED_UP και DROPPED_OFF πρέπει να αφορούν αίτημα που έχει
        //    ανατεθεί σε αυτόν τον ανελκυστήρα.
        //  - DROPPED_OFF ελευθερώνει τη θέση του αιτήματος μία μόνο φορά· αν
        //    ξανάρθει το ίδιο γεγονός (π.χ. επανάληψη αποστολής), αγνοείται.
        synchronized String handleEvent(String elevatorName, String event,
                                        String requestId, Integer floor) {
            int elevator = elevatorIndex(elevatorName);
            if (elevator < 0) {
                return "Unknown elevator.";
            }
            boolean pickedUp = "PICKED_UP".equals(event);
            boolean droppedOff = "DROPPED_OFF".equals(event);
            if (!pickedUp && !droppedOff && !"IDLE".equals(event)) {
                return "Unknown event.";
            }
            if (floor == null || floor < 0 || floor >= floorCount) {
                return "floor is missing or does not exist.";
            }

            if (!pickedUp && !droppedOff) {
                // IDLE: ο ανελκυστήρας τελείωσε τις στάσεις του.
                applyAssignments(algorithm.updateElevatorState(elevator, floor,
                        ElevatorAlgorithm.Elevator.Direction.IDLE,
                        ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE));
                return null;
            }

            if (requestId == null) {
                return "requestId is missing.";
            }
            RequestRecord record = recordOf(requestId);
            if (record == null) {
                return "Unknown request.";
            }
            if (!elevatorName.equals(record.elevator)) {
                return "Request " + record.requestId + " is not assigned to elevator "
                        + elevatorName + ".";
            }

            // Πρώτα η θέση, ώστε τα αιτήματα που περιμένουν να ανατεθούν με
            // τη σωστή απόσταση όταν ελευθερωθεί η θέση.
            applyAssignments(algorithm.updateElevatorState(elevator, floor,
                    algorithm.getDirection(elevator),
                    ElevatorAlgorithm.Elevator.ElevatorStatus.STOPPED));

            if (droppedOff && !record.seatReleased) {
                // Ο επιβάτης βγήκε: ελευθερώνεται μία θέση και ο αλγόριθμος
                // αναθέτει, με τη σειρά, όσα αιτήματα περιμένουν.
                record.seatReleased = true;
                applyAssignments(algorithm.passengerExited(elevator));
            }
            return null;
        }

        // Ο ανελκυστήρας δεν πήρε ποτέ την ανάθεση (καλείται από τον
        // AssignmentDispatcher). Το αίτημα ξαναμπαίνει στην ουρά ως WAITING,
        // για να το πάρει άλλος ανελκυστήρας. Μια ανάθεση από πριν από
        // POST /reset αγνοείται.
        synchronized void dispatchFailed(Dispatcher.Assignment assignment) {
            RequestRecord record = requestsStore.get(assignment.requestId());
            if (record == null || record.sent != assignment || record.seatReleased) {
                return;
            }
            ElevatorAlgorithm.Assignment.RequestStatus status = algorithm.handleFailedAssignment(
                    elevatorIndex(assignment.elevator()), record.startFloor,
                    record.destinationFloor, record.requestId, true);
            if (status == ElevatorAlgorithm.Assignment.RequestStatus.WAITING) {
                record.status = "WAITING";
                record.elevator = null;
                record.sent = null;
                System.err.println("Error: elevator " + assignment.elevator() + " never got request "
                        + assignment.requestId() + "; it waits for another elevator.");
            } else {
                // Γεμάτη ουρά: το αίτημα μένει ASSIGNED, χωρίς θέση.
                record.seatReleased = true;
                System.err.println("Error: elevator " + assignment.elevator() + " never got request "
                        + assignment.requestId() + " and the waiting queue is full.");
            }
            applyAssignments(algorithm.processWaitingQueue());
        }

        // Η κατάσταση ενός ανελκυστήρα από το GET /status του (StatusPoller).
        synchronized void statusReceived(int elevator, StatusPoller.Status status) {
            applyAssignments(algorithm.updateElevatorState(elevator, status.floor(),
                    status.direction(), status.state(), status.stops()));
        }

        // Ο ανελκυστήρας δεν απάντησε στο GET /status (StatusPoller).
        synchronized void statusMissing(int elevator) {
            algorithm.elevatorNotAnswering(elevator);
        }

        // GET /elevators: ό,τι ξέρει το κεντρικό για κάθε ανελκυστήρα. Οι
        // passengers είναι οι θέσεις που έχουν κρατηθεί: όσοι επιβάτες έχουν
        // ανατεθεί και δεν έχουν βγει ακόμα, μέσα ή σε αναμονή για επιβίβαση.
        synchronized String elevatorsJson() {
            int capacity = ElevatorAvailability.getCapacity();
            List<String> items = new ArrayList<>();
            for (int i = 0; i < elevatorCount; i++) {
                int passengers = ElevatorAvailability.getPeople(i);
                items.add("{\"id\": \"" + elevatorName(i) + "\", "
                        + "\"floor\": " + algorithm.getCurrentFloor(i) + ", "
                        + "\"direction\": \"" + algorithm.getDirection(i) + "\", "
                        + "\"status\": \"" + algorithm.getStatus(i) + "\", "
                        + "\"passengers\": " + passengers + ", "
                        + "\"capacity\": " + capacity + ", "
                        + "\"free\": " + (capacity - passengers) + "}");
            }
            return "[" + String.join(", ", items) + "]";
        }

        // "12" -> το αίτημα 12, ή null αν δεν υπάρχει.
        private RequestRecord recordOf(String requestId) {
            try {
                return requestsStore.get(Integer.parseInt(requestId.trim()));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        // Γράμμα -> θέση (A -> 0, B -> 1, ...), ή -1 αν δεν υπάρχει.
        private int elevatorIndex(String elevatorName) {
            if (elevatorName == null || elevatorName.length() != 1) {
                return -1;
            }
            int index = elevatorName.charAt(0) - 'A';
            return (index >= 0 && index < elevatorCount) ? index : -1;
        }

        // Θέση -> γράμμα (0 -> A, 1 -> B, ...).
        static String elevatorName(int index) {
            return String.valueOf((char) ('A' + index));
        }

        // Σημειώνει τις αναθέσεις και τις στέλνει στους ανελκυστήρες.
        private void applyAssignments(List<ElevatorAlgorithm.Assignment> assignments) {
            for (ElevatorAlgorithm.Assignment assignment : assignments) {
                RequestRecord record = requestsStore.get(assignment.getRequestId());
                if (record != null) {
                    record.status = "ASSIGNED";
                    record.elevator = elevatorName(assignment.getElevator());
                    record.sent = new Dispatcher.Assignment(record.elevator, record.requestId,
                            record.startFloor, record.destinationFloor);
                    dispatcher.dispatch(record.sent);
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
    // {"elevator": "A", "event": "DROPPED_OFF", "requestId": "1", "floor": 2,
    //  "timeMs": 1733140000123}. Το timeMs είναι για την αξιολόγηση.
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
                    extractString(body, "elevator"), extractString(body, "event"),
                    extractString(body, "requestId"), extractInt(body, "floor"));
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

    // GET /elevators: η εικόνα των ανελκυστήρων, όπως την ξέρει το κεντρικό.
    static class ElevatorsHandler implements HttpHandler {
        private final RequestService service;

        ElevatorsHandler(RequestService service) {
            this.service = service;
        }

        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equals(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 200, service.elevatorsJson());
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // POST /reset: σβήνει τα αιτήματα και ξεκινά την αρίθμηση από το 1.
    // 503 αν κάποιος ανελκυστήρας δεν έκανε reset.
    static class ResetHandler implements HttpHandler {
        private final RequestService service;

        ResetHandler(RequestService service) {
            this.service = service;
        }

        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equals(exchange.getRequestMethod())) {
                List<String> notReset = service.reset();
                if (notReset.isEmpty()) {
                    sendJsonResponse(exchange, 200, "{\"status\": \"RESET_SUCCESS\"}");
                } else {
                    sendError(exchange, 503, "Elevators not reset: " + String.join(", ", notReset));
                }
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
