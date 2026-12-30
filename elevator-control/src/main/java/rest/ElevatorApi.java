package rest;

import control.Elevator;
import control.ElevatorRoute;
import control.Path;
import control.Stop;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Η λογική των διαδρομών REST του ανελκυστήρα, χωρίς HTTP, ώστε να
// ελέγχεται με tests χωρίς δίκτυο. Ο ElevatorRestServer μόνο τη συνδέει
// με το Javalin.
public class ElevatorApi {

    // Η απάντηση μιας διαδρομής: κωδικός HTTP και σώμα που γίνεται JSON.
    public record Response(int status, Map<String, Object> body) {
    }

    // Ο ανελκυστήρας αυτού του προγράμματος.
    private final String elevatorName;

    // Τι άλλο γίνεται στο reset, π.χ. άδειασμα της ουράς γεγονότων.
    private final Runnable onReset;

    public ElevatorApi(String elevatorName) {
        this(elevatorName, () -> { });
    }

    public ElevatorApi(String elevatorName, Runnable onReset) {
        this.elevatorName = elevatorName;
        this.onReset = onReset;
    }

    // GET /status. Χωρίς ?elevator= δείχνει τον ανελκυστήρα αυτού του
    // προγράμματος· με άλλο γράμμα απαντά 400.
    public Response status(String requestedElevator) {
        String name = (requestedElevator == null)
                ? elevatorName
                : requestedElevator.trim().toUpperCase(Locale.ROOT);

        Elevator elevator;

        try {
            elevator = ElevatorRoute.getElevator(name);
        } catch (IllegalArgumentException e) {
            return error(e.getMessage());
        }

        // Με το κλείδωμα, γιατί οι στάσεις αλλάζουν από άλλα νήματα.
        synchronized (elevator) {
            return new Response(200, statusBody(elevator));
        }
    }

    // POST /assignments: δύο στάσεις, παραλαβή και αποβίβαση.
    public Response assign(ElevatorRestServer.AssignmentRequest request) {
        if (request == null
                || request.elevator == null
                || request.requestId == null
                || request.requestId.isBlank()
                || request.originFloor == null
                || request.destinationFloor == null) {

            return error("Missing required assignment fields");
        }

        String name = request.elevator.trim().toUpperCase(Locale.ROOT);

        // Άγνωστο γράμμα, όροφος εκτός ορίων, ίδιοι όροφοι ή διπλό id:
        // το assignRoute πετά IllegalArgumentException με τον λόγο.
        try {
            ElevatorRoute.assignRoute(
                    name,
                    request.originFloor,
                    request.destinationFloor,
                    request.requestId
            );
        } catch (IllegalArgumentException e) {
            return error(e.getMessage());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requestId", request.requestId);

        return new Response(202, body);
    }

    // POST /reset: ο ανελκυστήρας σταματά, ξεχνά επιβάτες και στάσεις,
    // επιστρέφει στον κατώτερο όροφο και πετά τα γεγονότα που δεν έχουν
    // σταλεί, ώστε το κεντρικό να μπορεί να ξαναρχίσει από το id 1.
    // 503 αν το νήμα κίνησης δεν σταμάτησε εγκαίρως.
    public Response reset() {
        Elevator elevator;

        try {
            elevator = ElevatorRoute.getElevator(elevatorName);
        } catch (IllegalArgumentException e) {
            return error(e.getMessage());
        }

        try {
            Path.reset(elevator);
        } catch (IllegalStateException e) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("error", e.getMessage());

            return new Response(503, body);
        }

        onReset.run();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "RESET_SUCCESS");

        return new Response(200, body);
    }

    // 400 με σώμα {"error": "..."}, όπως ορίζει η σύμβαση REST.
    public static Response error(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);

        return new Response(400, body);
    }

    private static Map<String, Object> statusBody(Elevator elevator) {
        Map<String, Object> response = new LinkedHashMap<>();

        response.put("elevator", elevator.getElevatorName());
        response.put("state", elevator.getStatus().toString());
        response.put("floor", elevator.getCurrentFloor());

        String direction = elevator.getDirection().toString();

        if (direction.equals("IDLE")) {
            direction = "NONE";
        }

        response.put("direction", direction);
        response.put("doors", elevator.getDoors().toString());
        response.put("load", elevator.getLoad());
        response.put("capacity", elevator.getCapacity());
        response.put("onboard", elevator.getOnboard());

        List<Map<String, Object>> stopsList = new ArrayList<>();

        for (Stop stop : elevator.getStops()) {

            Map<String, Object> stopData = new LinkedHashMap<>();

            stopData.put("floor", stop.getFloor());
            stopData.put("pickUp", stop.getPickUp());
            stopData.put("dropOff", stop.getDropOff());

            stopsList.add(stopData);
        }

        response.put("stops", stopsList);
        response.put("timestamp", Instant.now().toString());

        return response;
    }
}
