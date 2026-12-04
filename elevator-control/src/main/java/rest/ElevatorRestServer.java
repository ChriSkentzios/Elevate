package rest;

import io.javalin.Javalin;
import control.Elevator;
import control.ElevatorRoute;
import control.Stop;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ElevatorRestServer {

    public static void main(String[] args) {

        Javalin app = Javalin.create(config -> {

            // GET /status?elevator=A
            // GET /status?elevator=B
            config.routes.get("/status", ctx -> {

                String elevatorName = ctx.queryParam("elevator");

                if (elevatorName == null) {
                    ctx.status(400).result("Missing elevator parameter");
                    return;
                }

                elevatorName = elevatorName.trim().toUpperCase(Locale.ROOT);

                Elevator elevator;

                if (elevatorName.equals("A")) {
                    elevator = ElevatorRoute.A;
                } else if (elevatorName.equals("B")) {
                    elevator = ElevatorRoute.B;
                } else {
                    ctx.status(400).result("Invalid elevator. Use A or B.");
                    return;
                }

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

                ctx.json(response);
            });

            // POST /assignments
            config.routes.post("/assignments", ctx -> {

                AssignmentRequest request;

                try {
                    request = ctx.bodyAsClass(AssignmentRequest.class);
                } catch (Exception e) {
                    ctx.status(400).result("Invalid JSON request");
                    return;
                }

                if (request == null
                        || request.elevator == null
                        || request.requestId == null
                        || request.requestId.isBlank()
                        || request.originFloor == null
                        || request.destinationFloor == null) {

                    ctx.status(400).result("Missing required assignment fields");
                    return;
                }

                String elevatorName = request.elevator.trim()
                        .toUpperCase(Locale.ROOT);

                if (!elevatorName.equals("A") && !elevatorName.equals("B")) {
                    ctx.status(400).result("Invalid elevator. Use A or B.");
                    return;
                }

                try {

                    ElevatorRoute.assignRoute(
                            elevatorName,
                            request.originFloor,
                            request.destinationFloor,
                            request.requestId
                    );

                    Map<String, String> response = new LinkedHashMap<>();

                    response.put("requestId", request.requestId);

                    ctx.status(202).json(response);

                } catch (IllegalArgumentException e) {

                    ctx.status(400).result(e.getMessage());
                }
            });
        });

        app.start(8081);

        System.out.println("Elevator REST Server started on port 8081!");
    }

    // Data received from the central system
    public static class AssignmentRequest {

        public String elevator;
        public String requestId;
        public Integer originFloor;
        public Integer destinationFloor;

        public AssignmentRequest() {
        }
    }
}
