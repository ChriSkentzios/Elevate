package rest;

import io.javalin.Javalin;
import io.javalin.http.Context;
import control.ElevatorRoute;

// Ο server REST ενός ανελκυστήρα. Κάθε ανελκυστήρας είναι ξεχωριστό
// πρόγραμμα, π.χ. για τον C σε κτίριο 10 ορόφων:
//   java rest.ElevatorRestServer --elevator C --floors 10
public class ElevatorRestServer {

    public static void main(String[] args) {

        ElevatorOptions options;

        try {
            options = ElevatorOptions.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            System.err.println(ElevatorOptions.USAGE);
            System.exit(2);
            return;
        }

        // Μόνο ο ανελκυστήρας αυτού του προγράμματος, όροφοι 0 έως floors - 1.
        ElevatorRoute.configureSingle(
                options.getElevator(),
                0,
                options.getFloors() - 1,
                ElevatorRoute.DEFAULT_CAPACITY
        );

        ElevatorApi api = new ElevatorApi(options.getElevator());

        Javalin app = Javalin.create(config -> {

            // GET /status ή GET /status?elevator=A
            config.routes.get("/status", ctx ->
                    send(ctx, api.status(ctx.queryParam("elevator"))));

            // POST /assignments
            config.routes.post("/assignments", ctx -> {

                AssignmentRequest request;

                try {
                    request = ctx.bodyAsClass(AssignmentRequest.class);
                } catch (Exception e) {
                    send(ctx, ElevatorApi.error("Invalid JSON request"));
                    return;
                }

                send(ctx, api.assign(request));
            });
        });

        app.start(options.getPort());

        System.out.println("Elevator " + options.getElevator()
                + ": floors 0-" + (options.getFloors() - 1)
                + ", port " + options.getPort()
                + ", central system " + options.getCentral() + ".");
    }

    private static void send(Context ctx, ElevatorApi.Response response) {
        ctx.status(response.status()).json(response.body());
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
