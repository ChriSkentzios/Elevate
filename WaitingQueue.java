import java.util.LinkedList;
import java.util.Queue;

public class WaitingQueue {

    private static final int CAPACITY = 50;

    private static final Queue<Integer> startFloors =
            new LinkedList<>();

    private static final Queue<Integer> destinationFloors =
            new LinkedList<>();

    private static final Queue<Double> waitingTimes =
            new LinkedList<>();

    public static synchronized boolean addRequest(
            int startFloor, int destinationFloor) {

        if (startFloors.size() >= CAPACITY) {
            return false;
        }

        startFloors.add(startFloor);
        destinationFloors.add(destinationFloor);

        // Ο controller θα υπολογίσει τον χρόνο.
        waitingTimes.add(-1.0);

        return true;
    }

    // Ο controller αποθηκεύει την εκτίμηση χρόνου αναμονής.
    public static synchronized void setWaitingTime(
            double waitingTime) {

        if (waitingTimes.isEmpty()) {
            return;
        }

        if (waitingTime < 0) {
            throw new IllegalArgumentException(
                    "Waiting time cannot be negative");
        }

        Queue<Double> updatedTimes = new LinkedList<>(waitingTimes);
        updatedTimes.remove();
        updatedTimes.add(waitingTime);

        waitingTimes.clear();
        waitingTimes.addAll(updatedTimes);
    }

    public static synchronized double getWaitingTime() {
        if (waitingTimes.isEmpty()) {
            return 0;
        }

        double waitingTime = waitingTimes.peek();

        // -1 σημαίνει ότι δεν έχει υπολογιστεί ακόμη.
        return waitingTime;
    }

    public static synchronized int getNextStartFloor() {
        return startFloors.isEmpty() ? -1 : startFloors.peek();
    }

    public static synchronized int getNextDestinationFloor() {
        return destinationFloors.isEmpty()
                ? -1 : destinationFloors.peek();
    }

    public static synchronized void removeRequest() {
        if (!startFloors.isEmpty()) {
            startFloors.remove();
            destinationFloors.remove();
            waitingTimes.remove();
        }
    }
}
