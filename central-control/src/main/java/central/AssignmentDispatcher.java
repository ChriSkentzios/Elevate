package central;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;

// Στέλνει τις αναθέσεις του κεντρικού στους ανελκυστήρες (σύμβαση REST,
// ενότητα 4). Κάθε ανελκυστήρας έχει τη δική του ουρά και το δικό του
// νήμα, ώστε:
//  - οι αναθέσεις ενός ανελκυστήρα φτάνουν με τη σειρά που έγιναν·
//  - ένας ανελκυστήρας που δεν απαντά δεν καθυστερεί τους άλλους·
//  - το κεντρικό απαντά αμέσως στη διεπαφή, χωρίς να περιμένει το δίκτυο.
//
// Αν δεν υπάρξει απάντηση ή η απάντηση είναι 5xx, ξαναδοκιμάζει μετά από
// 0,5, 1 και 2 s. Αν αποτύχει και η τελευταία προσπάθεια, ή αν ο
// ανελκυστήρας απαντήσει 4xx (η ανάθεση δεν θα γίνει ποτέ δεκτή), καλεί
// τον onFailure, ώστε το κεντρικό να δώσει το αίτημα σε άλλον.
class AssignmentDispatcher implements Dispatcher {

    static final long[] RETRY_DELAYS_MS = {500, 1000, 2000};

    private final String host;
    private final int firstPort;
    private final AssignmentTransport transport;
    private final Sleeper sleeper;
    private final List<BlockingQueue<Assignment>> queues = new ArrayList<>();
    private volatile Consumer<Assignment> onFailure = assignment -> { };

    // Ο ανελκυστήρας με θέση i (A = 0) ακούει στη θύρα firstPort + i.
    AssignmentDispatcher(String host, int firstPort, int elevatorCount,
                         AssignmentTransport transport, Sleeper sleeper) {
        this.host = host;
        this.firstPort = firstPort;
        this.transport = transport;
        this.sleeper = sleeper;
        for (int i = 0; i < elevatorCount; i++) {
            queues.add(new LinkedBlockingQueue<>());
        }
    }

    // Ξεκινά ένα νήμα ανά ανελκυστήρα. Τα νήματα είναι daemon, ώστε να μην
    // κρατούν ζωντανό το πρόγραμμα όταν σταματήσει ο server.
    void start(Consumer<Assignment> onFailure) {
        this.onFailure = onFailure;
        for (int i = 0; i < queues.size(); i++) {
            BlockingQueue<Assignment> queue = queues.get(i);
            String name = "assignments-" + CentralCostRestServer.RequestService.elevatorName(i);
            Thread worker = new Thread(() -> work(queue), name);
            worker.setDaemon(true);
            worker.start();
        }
    }

    @Override
    public void dispatch(Assignment assignment) {
        int index = indexOf(assignment.elevator());
        if (index < 0 || index >= queues.size()) {
            throw new IllegalArgumentException("Unknown elevator: " + assignment.elevator());
        }
        queues.get(index).add(assignment);
    }

    @Override
    public void clear() {
        for (BlockingQueue<Assignment> queue : queues) {
            queue.clear();
        }
    }

    // Μία προσπάθεια ανά ανελκυστήρα, και μία δεύτερη, αμέσως, μόνο αν η
    // πρώτη δεν πάρει καμία απάντηση (IOException, π.χ. κομμένη σύνδεση).
    // Χωρίς τις καθυστερήσεις των αναθέσεων, γιατί στο reset το κεντρικό
    // περιμένει και δεν δέχεται αιτήματα. Μια απάντηση που δεν είναι 2xx
    // δεν ξαναδοκιμάζεται. Όποιος δεν απαντήσει τελικά με 2xx αναφέρεται,
    // ώστε το κεντρικό να το πει σε όποιον ζήτησε το reset.
    @Override
    public List<String> resetElevators() {
        List<String> notReset = new ArrayList<>();
        for (int i = 0; i < queues.size(); i++) {
            String elevator = CentralCostRestServer.RequestService.elevatorName(i);
            String url = "http://" + host + ":" + (firstPort + i) + "/reset";
            String problem = resetOne(elevator, url);
            if (problem != null) {
                System.err.println("Error: elevator " + elevator + " was not reset (" + problem + ").");
                notReset.add(elevator);
            }
        }
        return notReset;
    }

    // Ένα reset, με τη δεύτερη προσπάθεια σε IOException. null αν πέτυχε,
    // αλλιώς η περιγραφή του προβλήματος.
    private String resetOne(String elevator, String url) {
        try {
            int status;
            try {
                status = transport.post(url, "{}");
            } catch (IOException first) {
                System.err.println("Warning: resetting elevator " + elevator
                        + " failed (" + first + "), trying once more.");
                status = transport.post(url, "{}");
            }
            return (status >= 200 && status < 300) ? null : "HTTP " + status;
        } catch (IOException e) {
            return e.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted";
        }
    }

    // Πόσες αναθέσεις περιμένουν ακόμα να σταλούν (για τα tests).
    int pending() {
        int total = 0;
        for (BlockingQueue<Assignment> queue : queues) {
            total += queue.size();
        }
        return total;
    }

    String urlFor(String elevator) {
        return "http://" + host + ":" + (firstPort + indexOf(elevator)) + "/assignments";
    }

    static String toJson(Assignment assignment) {
        // Το requestId στέλνεται ως κείμενο ("1"), όπως παντού στη σύμβαση.
        return "{\"elevator\": \"" + assignment.elevator() + "\", "
                + "\"requestId\": \"" + assignment.requestId() + "\", "
                + "\"originFloor\": " + assignment.originFloor() + ", "
                + "\"destinationFloor\": " + assignment.destinationFloor() + "}";
    }

    private void work(BlockingQueue<Assignment> queue) {
        try {
            while (true) {
                Assignment assignment = queue.take();
                if (!deliver(assignment)) {
                    try {
                        onFailure.accept(assignment);
                    } catch (RuntimeException e) {
                        // Ένα λάθος εδώ δεν πρέπει να σταματήσει το νήμα.
                        System.err.println("Error: handling the failed assignment of request "
                                + assignment.requestId() + " failed: " + e);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Μία ανάθεση, με τις επαναλήψεις της. true αν ο ανελκυστήρας τη δέχτηκε.
    boolean deliver(Assignment assignment) throws InterruptedException {
        String url = urlFor(assignment.elevator());
        String json = toJson(assignment);
        String lastProblem = null;

        for (int attempt = 0; attempt <= RETRY_DELAYS_MS.length; attempt++) {
            if (attempt > 0) {
                sleeper.sleep(RETRY_DELAYS_MS[attempt - 1]);
            }
            try {
                int status = transport.post(url, json);
                if (status >= 200 && status < 300) {
                    return true;
                }
                if (status < 500) {
                    // Ο ανελκυστήρας απάντησε ότι η ανάθεση είναι λάθος·
                    // η επανάληψη θα πάρει την ίδια απάντηση.
                    System.err.println("Error: elevator " + assignment.elevator()
                            + " rejected request " + assignment.requestId()
                            + " with HTTP " + status + ".");
                    return false;
                }
                lastProblem = "HTTP " + status;
            } catch (IOException e) {
                lastProblem = e.toString();
            }
            System.err.println("Warning: sending request " + assignment.requestId()
                    + " to elevator " + assignment.elevator() + " failed (" + lastProblem + ").");
        }

        System.err.println("Error: gave up sending request " + assignment.requestId()
                + " to elevator " + assignment.elevator() + " after "
                + (RETRY_DELAYS_MS.length + 1) + " attempts.");
        return false;
    }

    private static int indexOf(String elevator) {
        return (elevator == null || elevator.length() != 1) ? -1 : elevator.charAt(0) - 'A';
    }
}
