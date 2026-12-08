package rest;

import control.ElevatorEvent;
import control.ElevatorEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.LinkedBlockingDeque;

// Στέλνει τα γεγονότα του ανελκυστήρα σε μία διεύθυνση (POST /events), με
// τη σειρά που έγιναν. Το Path απλώς τα βάζει σε μια ουρά, που είναι
// ακαριαίο, και ένα δικό της νήμα τα στέλνει ένα-ένα. Έτσι ο ανελκυστήρας
// δεν περιμένει ποτέ το δίκτυο. Κάθε διεύθυνση έχει δική της ουρά, ώστε
// ένα κλειστό σύστημα να μην καθυστερεί τα γεγονότα των άλλων.
public class EventSender implements ElevatorEventListener {

    // Πόσα γεγονότα κρατά η ουρά· όταν γεμίσει, φεύγουν τα παλαιότερα.
    static final int QUEUE_LIMIT = 1000;

    // Αναμονή πριν από κάθε επανάληψη: 1 προσπάθεια και έως 3 επαναλήψεις.
    static final long[] RETRY_DELAYS_MS = {500, 1000, 2000};

    private final String eventsUrl;
    private final EventTransport transport;
    private final Sleeper sleeper;
    private final BlockingDeque<ElevatorEvent> queue;

    // baseUrl: π.χ. http://localhost:8080, χωρίς «/» στο τέλος.
    public EventSender(String baseUrl) {
        this(baseUrl, new JdkEventTransport(), Thread::sleep, QUEUE_LIMIT);
    }

    EventSender(String baseUrl, EventTransport transport,
                Sleeper sleeper, int queueLimit) {
        this.eventsUrl = baseUrl + "/events";
        this.transport = transport;
        this.sleeper = sleeper;
        this.queue = new LinkedBlockingDeque<>(queueLimit);
    }

    // Ξεκινά το νήμα αποστολής. Είναι daemon, ώστε να μην κρατά ανοιχτό
    // το πρόγραμμα.
    public void start() {
        Thread worker = new Thread(this::sendForever,
                "events to " + eventsUrl);
        worker.setDaemon(true);
        worker.start();
    }

    // Καλείται από το νήμα κίνησης: μπαίνει στην ουρά και επιστρέφει.
    @Override
    public void onEvent(ElevatorEvent event) {
        synchronized (queue) {
            while (!queue.offerLast(event)) {
                ElevatorEvent dropped = queue.pollFirst();
                warn("queue full, dropped " + describe(dropped));
            }
        }
    }

    private void sendForever() {
        try {
            while (true) {
                deliver(queue.takeFirst());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Στέλνει ένα γεγονός. Επαναλαμβάνει μόνο όταν δεν υπάρχει απάντηση ή
    // η απάντηση είναι 5xx· ένα 4xx θα απορριφθεί πάντα, οπότε δεν
    // επαναλαμβάνεται. Επιστρέφει αν το δέχτηκε ο παραλήπτης.
    boolean deliver(ElevatorEvent event) throws InterruptedException {
        String json = toJson(event);

        for (int attempt = 0; ; attempt++) {
            String problem;

            try {
                int status = transport.post(eventsUrl, json);

                if (status >= 200 && status < 300) {
                    return true;
                }

                if (status < 500) {
                    warn(describe(event) + " refused with " + status);
                    return false;
                }

                problem = "answered " + status;
            } catch (IOException e) {
                problem = "no answer (" + e.getClass().getSimpleName()
                        + ")";
            }

            if (attempt == RETRY_DELAYS_MS.length) {
                warn("gave up on " + describe(event) + ": " + problem);
                return false;
            }

            sleeper.sleep(RETRY_DELAYS_MS[attempt]);
        }
    }

    // POST /reset: πετά τα γεγονότα που δεν έχουν σταλεί ακόμα, ώστε να
    // μη φτάσουν γεγονότα παλιών αιτημάτων μετά το reset.
    public void clear() {
        synchronized (queue) {
            queue.clear();
        }
    }

    // Τα γεγονότα που περιμένουν ακόμα, με τη σειρά τους.
    List<ElevatorEvent> queuedEvents() {
        synchronized (queue) {
            return new ArrayList<>(queue);
        }
    }

    // Το JSON της σύμβασης REST, ενότητα 6.
    static String toJson(ElevatorEvent event) {
        String requestId = (event.requestId() == null)
                ? "null"
                : "\"" + escape(event.requestId()) + "\"";

        return "{\"elevator\": \"" + escape(event.elevator()) + "\", "
                + "\"event\": \"" + event.event() + "\", "
                + "\"requestId\": " + requestId + ", "
                + "\"floor\": " + event.floor() + ", "
                + "\"timeMs\": " + event.timeMs() + "}";
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String describe(ElevatorEvent event) {
        return event.event() + " of elevator " + event.elevator()
                + (event.requestId() == null
                ? ""
                : " for request " + event.requestId());
    }

    private void warn(String message) {
        System.err.println("Warning: " + eventsUrl + ": " + message);
    }
}
