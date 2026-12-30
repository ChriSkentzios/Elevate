package central;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Ρωτά κάθε δευτερόλεπτο το GET /status κάθε ανελκυστήρα (σύμβαση REST,
// ενότητα 5), ώστε ο αλγόριθμος να ξέρει τη θέση του και τις στάσεις που
// του μένουν και όταν κινείται, όχι μόνο όταν σταματά. Όποιον δεν απαντά
// τον αναφέρει στον onNoAnswer, ώστε να μην πάρει αναθέσεις.
class StatusPoller {

    static final long INTERVAL_MS = 1000;

    private static final Pattern FLOOR = Pattern.compile("\"floor\"\\s*:\\s*(\\d+)");

    // Η κατάσταση ενός ανελκυστήρα, όπως τη χρειάζεται ο αλγόριθμος.
    record Status(int floor, ElevatorAlgorithm.Elevator.Direction direction,
                  ElevatorAlgorithm.Elevator.ElevatorStatus state, List<Integer> stops) {
    }

    // Η κλήση GET, πίσω από ένα interface ώστε τα tests να μη χρειάζονται δίκτυο.
    @FunctionalInterface
    interface StatusTransport {

        // Το σώμα μιας απάντησης 200. IOException για κάθε άλλη απάντηση ή
        // αν δεν υπάρξει απάντηση.
        String get(String url) throws IOException, InterruptedException;
    }

    private final String host;
    private final int firstPort;
    private final int elevatorCount;
    private final StatusTransport transport;
    private final Sleeper sleeper;
    private final BiConsumer<Integer, Status> listener;
    private final IntConsumer onNoAnswer;

    // Ο ανελκυστήρας με θέση i (A = 0) ακούει στη θύρα firstPort + i.
    StatusPoller(String host, int firstPort, int elevatorCount, StatusTransport transport,
                 Sleeper sleeper, BiConsumer<Integer, Status> listener,
                 IntConsumer onNoAnswer) {
        this.host = host;
        this.firstPort = firstPort;
        this.elevatorCount = elevatorCount;
        this.transport = transport;
        this.sleeper = sleeper;
        this.listener = listener;
        this.onNoAnswer = onNoAnswer;
    }

    // Ξεκινά το νήμα· daemon, ώστε να μην κρατά ζωντανό το πρόγραμμα.
    void start() {
        Thread worker = new Thread(() -> {
            try {
                while (true) {
                    pollOnce();
                    sleeper.sleep(INTERVAL_MS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "status-poller");
        worker.setDaemon(true);
        worker.start();
    }

    // Μία ερώτηση σε κάθε ανελκυστήρα.
    void pollOnce() throws InterruptedException {
        for (int i = 0; i < elevatorCount; i++) {
            Status status;
            try {
                status = parse(transport.get("http://" + host + ":" + (firstPort + i) + "/status"));
            } catch (IOException e) {
                onNoAnswer.accept(i);
                continue;
            }
            if (status == null) {
                continue;
            }
            try {
                listener.accept(i, status);
            } catch (RuntimeException e) {
                // Ένα λάθος εδώ δεν πρέπει να σταματήσει το νήμα.
                System.err.println("Error: the status of elevator "
                        + CentralCostRestServer.RequestService.elevatorName(i)
                        + " was not used: " + e);
            }
        }
    }

    // Το JSON του GET /status, ή null αν λείπει κάτι.
    static Status parse(String json) {
        Integer floor = CentralCostRestServer.extractInt(json, "floor");
        String state = CentralCostRestServer.extractString(json, "state");
        String direction = CentralCostRestServer.extractString(json, "direction");
        int stopsStart = json.indexOf("\"stops\"");
        if (floor == null || state == null || direction == null || stopsStart < 0) {
            return null;
        }

        ElevatorAlgorithm.Elevator.ElevatorStatus algorithmState;
        switch (state) {
            case "MOVING":
                algorithmState = ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING;
                break;
            case "DOORS_OPEN":
                algorithmState = ElevatorAlgorithm.Elevator.ElevatorStatus.STOPPED;
                break;
            case "IDLE":
                algorithmState = ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE;
                break;
            default:
                return null;
        }

        ElevatorAlgorithm.Elevator.Direction algorithmDirection;
        if ("UP".equals(direction)) {
            algorithmDirection = ElevatorAlgorithm.Elevator.Direction.UP;
        } else if ("DOWN".equals(direction)) {
            algorithmDirection = ElevatorAlgorithm.Elevator.Direction.DOWN;
        } else {
            algorithmDirection = ElevatorAlgorithm.Elevator.Direction.IDLE;
        }

        List<Integer> stops = new ArrayList<>();
        Matcher matcher = FLOOR.matcher(json.substring(stopsStart));
        while (matcher.find()) {
            stops.add(Integer.valueOf(matcher.group(1)));
        }
        return new Status(floor, algorithmDirection, algorithmState, stops);
    }
}
