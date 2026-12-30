package control;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class Path {

    private static final long FLOOR_TRAVEL_TIME = 1900;
    private static final long DOOR_OPEN_TIME = 3000;

    // Πόσο περιμένει το reset να σταματήσει το νήμα κίνησης.
    private static final long RESET_WAIT_TIME = 5000;

    // Οι ανελκυστήρες που κινούνται, με το νήμα κίνησης του καθενός, ώστε
    // το reset να μπορεί να το σταματήσει.
    private static final Map<Elevator, Thread> activeElevators =
            new IdentityHashMap<>();

    // Ποιος μαθαίνει τα γεγονότα (PICKED_UP, DROPPED_OFF, IDLE).
    // Προεπιλογή: κανείς.
    private static volatile ElevatorEventListener eventListener =
            ElevatorEventListener.NONE;

    public static void setEventListener(ElevatorEventListener listener) {
        eventListener = (listener == null)
                ? ElevatorEventListener.NONE
                : listener;
    }

    public static void executeRoute(
            Elevator elevator, int startFloor, int destFloor) {

        if (elevator == null) {
            throw new IllegalArgumentException(
                    "Elevator cannot be null"
            );
        }

        startWorkerIfNeeded(elevator);
    }

    private static void startWorkerIfNeeded(Elevator elevator) {
        synchronized (Path.class) {
            synchronized (elevator) {
                if (activeElevators.containsKey(elevator)) {
                    return;
                }

                if (elevator.getStops().isEmpty()) {
                    return;
                }

                Thread worker = new Thread(
                        () -> processRequests(elevator)
                );

                activeElevators.put(elevator, worker);
                worker.start();
            }
        }
    }

    private static void processRequests(Elevator elevator) {
        try {
            while (true) {
                Stop nextStop;
                ElevatorEvent idleEvent = null;

                synchronized (Path.class) {
                    synchronized (elevator) {
                        nextStop = chooseNextStop(elevator);

                        if (nextStop == null) {
                            elevator.setDirection(
                                    Elevator.Direction.IDLE
                            );
                            elevator.setStatus(
                                    Elevator.ElevatorStatus.IDLE
                            );
                            activeElevators.remove(elevator);
                            System.out.println(elevator.getStatusLine());

                            idleEvent = event(elevator,
                                    ElevatorEvent.Type.IDLE, null);
                        }
                    }
                }

                // Έξω από τα κλειδώματα: ο listener δεν καθυστερεί κανέναν.
                if (idleEvent != null) {
                    notifyListener(idleEvent);
                    return;
                }

                // Ένας όροφος τη φορά, ώστε να μετρούν και οι στάσεις που
                // προστέθηκαν στο μεταξύ.
                if (nextStop.getFloor() == elevator.getCurrentFloor()) {
                    serveStop(elevator, nextStop);
                } else {
                    moveOneFloor(elevator);
                }
            }
        } catch (RuntimeException exception) {
            synchronized (Path.class) {
                synchronized (elevator) {
                    elevator.setDirection(Elevator.Direction.IDLE);
                    elevator.setStatus(Elevator.ElevatorStatus.IDLE);
                    activeElevators.remove(elevator);
                }
            }

            // Η διακοπή έρχεται μόνο από το reset, οπότε δεν είναι σφάλμα.
            if (Thread.currentThread().isInterrupted()) {
                System.out.println(
                        "Elevator " + elevator.getElevatorName()
                                + " was reset."
                );
                return;
            }

            System.err.println(
                    "Elevator " + elevator.getElevatorName()
                            + " stopped: " + exception.getMessage()
            );
        }
    }

    // POST /reset: σταματά το νήμα κίνησης, αν υπάρχει, και μετά ο
    // ανελκυστήρας ξεκινά από την αρχή. Έτσι δεν βγαίνει κανένα γεγονός
    // για τα παλιά αιτήματα μετά το reset. IllegalStateException αν το
    // νήμα δεν σταματήσει εγκαίρως.
    public static void reset(Elevator elevator) {

        if (elevator == null) {
            throw new IllegalArgumentException(
                    "Elevator cannot be null"
            );
        }

        Thread worker;

        synchronized (Path.class) {
            worker = activeElevators.get(elevator);
        }

        if (worker != null) {
            worker.interrupt();

            try {
                worker.join(RESET_WAIT_TIME);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();

                throw new IllegalStateException(
                        "Reset was interrupted", exception
                );
            }

            if (worker.isAlive()) {
                throw new IllegalStateException(
                        "Elevator " + elevator.getElevatorName()
                                + " did not stop in time"
                );
            }
        }

        synchronized (Path.class) {
            synchronized (elevator) {
                elevator.reset();
                System.out.println(elevator.getStatusLine());
            }
        }
    }

    // Διαλέγει την επόμενη στάση και την κατεύθυνση. Πρώτα η πλησιέστερη
    // που εξυπηρετεί την τωρινή κατεύθυνση. Αν δεν υπάρχει και δεν είναι
    // κανείς μέσα, η πιο μακρινή: όσοι μένουν πάνω κατεβαίνουν, οπότε
    // πηγαίνει στον πιο ψηλό και παίρνει τους άλλους στον γυρισμό (και το
    // αντίστροφο κάτω). Αλλιώς αλλάζει κατεύθυνση.
    private static Stop chooseNextStop(Elevator elevator) {
        // Μόνο στάσεις όπου υπάρχει κάτι να γίνει τώρα.
        List<Stop> stops = new ArrayList<>();

        for (Stop stop : elevator.getStops()) {
            if (isReady(elevator, stop)) {
                stops.add(stop);
            }
        }

        if (stops.isEmpty()) {
            return null;
        }

        int currentFloor = elevator.getCurrentFloor();
        Elevator.Direction direction = elevator.getDirection();

        if (direction == Elevator.Direction.IDLE) {
            direction = directionOfNearest(stops, currentFloor);
        }

        for (int i = 0; i < 2; i++) {
            Stop nearest = null;
            Stop farthest = null;

            for (Stop stop : stops) {
                if (!isAhead(stop, currentFloor, direction)) {
                    continue;
                }

                int distance = Math.abs(stop.getFloor() - currentFloor);

                if (hasRequestInDirection(elevator, stop, direction)
                        && (nearest == null || distance
                        < Math.abs(nearest.getFloor() - currentFloor))) {
                    nearest = stop;
                }

                if (farthest == null || distance
                        > Math.abs(farthest.getFloor() - currentFloor)) {
                    farthest = stop;
                }
            }

            if (nearest != null) {
                elevator.setDirection(direction);
                return nearest;
            }

            if (farthest != null && elevator.getLoad() == 0) {
                // Στην πιο μακρινή στάση γυρίζει προς τα πίσω.
                elevator.setDirection(farthest.getFloor() == currentFloor
                        ? opposite(direction)
                        : direction);
                return farthest;
            }

            direction = opposite(direction);
        }

        return null;
    }

    // Οι όροφοι των επόμενων στάσεων με τη σειρά: ένα αντίγραφο του
    // ανελκυστήρα κάνει τη διαδρομή με την ίδια επιλογή στάσεων, χωρίς
    // αναμονές.
    static List<Integer> nextStops(Elevator elevator) {
        Elevator copy = new Elevator(elevator.getElevatorName(),
                elevator.getMinFloor(), elevator.getMaxFloor(),
                Integer.MAX_VALUE);
        copy.setCurrentFloor(elevator.getCurrentFloor());
        copy.setDirection(elevator.getDirection());
        elevator.getOnboard().forEach(copy::addPassenger);

        for (Stop stop : elevator.getStops()) {
            Stop stopCopy = new Stop(stop.getFloor());
            stop.getPickUp().forEach(stopCopy::addPickUp);
            stop.getDropOff().forEach(stopCopy::addDropOff);
            copy.addStop(stopCopy);
        }

        List<Integer> floors = new ArrayList<>();
        Stop next = chooseNextStop(copy);

        while (next != null) {
            if (next.getFloor() != copy.getCurrentFloor()) {
                copy.setCurrentFloor(next.getFloor());
            } else {
                floors.add(next.getFloor());

                for (String requestId : onboardDropOffs(copy, next)) {
                    copy.removePassenger(requestId);
                    next.removeDropOff(requestId);
                }

                for (String requestId : next.getPickUp()) {
                    copy.addPassenger(requestId);
                    next.removePickUp(requestId);
                }
            }

            next = chooseNextStop(copy);
        }

        return floors;
    }

    private static Elevator.Direction directionOfNearest(
            List<Stop> stops, int currentFloor) {

        Stop nearest = stops.get(0);

        for (Stop stop : stops) {
            if (Math.abs(stop.getFloor() - currentFloor)
                    < Math.abs(nearest.getFloor() - currentFloor)) {
                nearest = stop;
            }
        }

        return nearest.getFloor() >= currentFloor
                ? Elevator.Direction.UP
                : Elevator.Direction.DOWN;
    }

    // Ο τωρινός όροφος μετρά και για τις δύο κατευθύνσεις.
    private static boolean isAhead(
            Stop stop, int currentFloor, Elevator.Direction direction) {

        return direction == Elevator.Direction.UP
                ? stop.getFloor() >= currentFloor
                : stop.getFloor() <= currentFloor;
    }

    private static Elevator.Direction opposite(
            Elevator.Direction direction) {

        return direction == Elevator.Direction.UP
                ? Elevator.Direction.DOWN
                : Elevator.Direction.UP;
    }

    private static boolean hasRequestInDirection(
            Elevator elevator,
            Stop stop,
            Elevator.Direction direction) {

        if (!onboardDropOffs(elevator, stop).isEmpty()) {
            return true;
        }

        for (String requestId : stop.getPickUp()) {
            Stop destination = findDestinationStop(
                    elevator, requestId
            );

            if (destination == null) {
                continue;
            }

            if (direction == Elevator.Direction.UP
                    && destination.getFloor() > stop.getFloor()) {
                return true;
            }

            if (direction == Elevator.Direction.DOWN
                    && destination.getFloor() < stop.getFloor()) {
                return true;
            }
        }

        return false;
    }

    // Μια στάση είναι έτοιμη αν κάποιος περιμένει να μπει ή αν κάποιος
    // που είναι ήδη μέσα βγαίνει εκεί. Η αποβίβαση ενός επιβάτη που δεν
    // έχει μπει ακόμα περιμένει, μέχρι να τον πάρει ο ανελκυστήρας.
    private static boolean isReady(Elevator elevator, Stop stop) {
        return !stop.getPickUp().isEmpty()
                || !onboardDropOffs(elevator, stop).isEmpty();
    }

    private static List<String> onboardDropOffs(
            Elevator elevator, Stop stop) {

        List<String> dropOffs = stop.getDropOff();
        dropOffs.retainAll(elevator.getOnboard());
        return dropOffs;
    }

    private static Stop findDestinationStop(
            Elevator elevator, String requestId) {

        for (Stop stop : elevator.getStops()) {
            if (stop.getDropOff().contains(requestId)) {
                return stop;
            }
        }

        return null;
    }

    private static void moveOneFloor(Elevator elevator) {
        synchronized (elevator) {
            elevator.setStatus(Elevator.ElevatorStatus.MOVING);
            elevator.moveOneFloor();
            System.out.println(elevator.getStatusLine());
        }

        waitFor(FLOOR_TRAVEL_TIME);
    }

    private static void serveStop(Elevator elevator, Stop stop) {
        List<ElevatorEvent> events = new ArrayList<>();

        synchronized (elevator) {
            if (!isReady(elevator, stop)) {
                return;
            }

            validateStopRequests(elevator,
                    onboardDropOffs(elevator, stop), stop.getPickUp());

            elevator.setStatus(
                    Elevator.ElevatorStatus.DOORS_OPEN
            );
            System.out.println(elevator.getStatusLine());
            elevator.setDoors(Elevator.DoorState.OPEN);
        }

        // Χωρίς το κλείδωμα, ώστε να μπαίνουν νέες αναθέσεις όσο οι πόρτες
        // είναι ανοιχτές.
        waitFor(DOOR_OPEN_TIME);

        synchronized (elevator) {
            // Από την αρχή, για να μπει και όποιος ήρθε στο μεταξύ.
            List<String> dropOffs = onboardDropOffs(elevator, stop);
            List<String> pickUps = stop.getPickUp();

            validateStopRequests(elevator, dropOffs, pickUps);

            // Ο χρόνος κάθε γεγονότος μετριέται τη στιγμή που μπαίνει ή
            // βγαίνει ο επιβάτης.
            for (String requestId : dropOffs) {
                elevator.removePassenger(requestId);
                stop.removeDropOff(requestId);
                events.add(event(elevator,
                        ElevatorEvent.Type.DROPPED_OFF, requestId));
            }

            for (String requestId : pickUps) {
                elevator.addPassenger(requestId);
                stop.removePickUp(requestId);
                events.add(event(elevator,
                        ElevatorEvent.Type.PICKED_UP, requestId));
            }

            elevator.setDoors(Elevator.DoorState.CLOSED);

            // Η στάση μένει όσο έχει αποβιβάσεις επιβατών που δεν μπήκαν.
            if (stop.getPickUp().isEmpty() && stop.getDropOff().isEmpty()) {
                elevator.removeStop(stop);
            }
        }

        // Έξω από το κλείδωμα του ανελκυστήρα, με τη σειρά που έγιναν.
        for (ElevatorEvent event : events) {
            notifyListener(event);
        }
    }

    private static ElevatorEvent event(Elevator elevator,
                                       ElevatorEvent.Type type,
                                       String requestId) {
        return new ElevatorEvent(
                elevator.getElevatorName(),
                type,
                requestId,
                elevator.getCurrentFloor(),
                System.currentTimeMillis()
        );
    }

    // Ένα λάθος του listener δεν πρέπει να σταματά την κίνηση.
    private static void notifyListener(ElevatorEvent event) {
        try {
            eventListener.onEvent(event);
        } catch (RuntimeException exception) {
            System.err.println(
                    "Event " + event.event() + " of elevator "
                            + event.elevator() + " was not reported: "
                            + exception.getMessage()
            );
        }
    }

    private static void validateStopRequests(
            Elevator elevator,
            List<String> dropOffs,
            List<String> pickUps) {

        List<String> passengers = new ArrayList<>(
                elevator.getOnboard()
        );

        for (String requestId : dropOffs) {
            if (!passengers.remove(requestId)) {
                throw new IllegalStateException(
                        "Passenger is not inside the elevator: "
                                + requestId
                );
            }
        }

        for (String requestId : pickUps) {
            if (passengers.contains(requestId)) {
                throw new IllegalStateException(
                        "Passenger is already inside the elevator: "
                                + requestId
                );
            }

            passengers.add(requestId);
        }

        if (passengers.size() > elevator.getCapacity()) {
            throw new IllegalStateException(
                    "Elevator capacity exceeded"
            );
        }
    }

    private static void waitFor(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "Elevator movement was interrupted",
                    exception
            );
        }
    }
}
