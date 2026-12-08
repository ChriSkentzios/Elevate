package central;

import java.util.LinkedList;
import java.util.Queue;

public class WaitingQueue {

    private static final int CAPACITY = 50;

    private static final Queue<Request> waitingqueue =
            new LinkedList<>();

    public static class Request {

        private final int requestId;
        private final int startfloor;
        private final int destfloor;

        public Request(int startfloor, int destfloor, int requestId) {

            this.requestId = requestId;
            this.startfloor = startfloor;
            this.destfloor = destfloor;
        }

        public int getRequestId() {
            return requestId;
        }

        public int getStartfloor() {
            return startfloor;
        }

        public int getDestfloor() {
            return destfloor;
        }
    }

    // Προσθήκη νέου αιτήματος
    public static synchronized Request addRequest(int startfloor, int destfloor, int requestId) {

        if (waitingqueue.size() >= CAPACITY) {
            return null;
        }

        Request request = new Request(startfloor, destfloor, requestId);

        waitingqueue.add(request);

        return request;
    }

    // Επιστροφή πρώτου αιτήματος
    public static synchronized Request firstRequest() {
        return waitingqueue.peek();
    }

    // Αφαίρεση πρώτου αιτήματος
    public static synchronized void removeRequest() {
        waitingqueue.poll();
    }

    // Έλεγχος αν η ουρά είναι άδεια
    public static synchronized boolean EmptyQueue() {
        return waitingqueue.isEmpty();
    }

    // Επιστροφή θέσης αιτήματος στην ουρά
    public static synchronized int getQueuePosition(int id) {

        int position = 1;

        for (Request request : waitingqueue) {

            if (request.getRequestId() == id) {
                return position;
            }

            position++;
        }

        return -1;
    }

    // Μέγεθος ουράς
    public static synchronized int getQueueSize() {
        return waitingqueue.size();
    }

    // Αδειάζει την ουρά (POST /reset του κεντρικού).
    public static synchronized void clear() {
        waitingqueue.clear();
    }
}
