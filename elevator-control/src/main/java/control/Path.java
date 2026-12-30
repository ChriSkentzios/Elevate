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

                moveToFloor(elevator, nextStop.getFloor());

                Stop currentStop;

                // Μια ανάθεση μπορεί να προσθέτει στάση την ίδια στιγμή.
                synchronized (elevator) {
                    currentStop = elevator.getStopAtFloor(
                            elevator.getCurrentFloor()
                    );
                }

                if (currentStop != null) {
                    serveStop(elevator, currentStop);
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

        for (Stop stop : stops) {
            if (stop.getFloor() == currentFloor) {
                return stop;
            }
        }

        Stop selectedStop = findStopInDirection(
                elevator, stops, direction
        );

        if (selectedStop != null) {
            return selectedStop;
        }

        Elevator.Direction oppositeDirection =
                direction == Elevator.Direction.UP
                        ? Elevator.Direction.DOWN
                        : Elevator.Direction.UP;

        if (direction == Elevator.Direction.IDLE) {
            return findNearestStop(elevator, stops);
        }

        selectedStop = findStopInDirection(
                elevator, stops, oppositeDirection
        );

        if (selectedStop != null) {
            elevator.setDirection(oppositeDirection);
            return selectedStop;
        }

        return findNearestStop(elevator, stops);
    }

    private static Stop findStopInDirection(
            Elevator elevator,
            List<Stop> stops,
            Elevator.Direction direction) {

        if (direction == Elevator.Direction.IDLE) {
            return null;
        }

        Stop selectedStop = null;
        int currentFloor = elevator.getCurrentFloor();

        for (Stop stop : stops) {
            int floor = stop.getFloor();

            boolean ahead =
                    direction == Elevator.Direction.UP
                            ? floor > currentFloor
                            : floor < currentFloor;

            if (!ahead) {
                continue;
            }

            if (hasRequestInDirection(elevator, stop, direction)) {
                if (selectedStop == null
                        || (direction == Elevator.Direction.UP
                        && floor < selectedStop.getFloor())
                        || (direction == Elevator.Direction.DOWN
                        && floor > selectedStop.getFloor())) {

                    selectedStop = stop;
                }
            }
        }

        return selectedStop;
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

    private static Stop findNearestStop(
            Elevator elevator, List<Stop> stops) {

        Stop nearest = null;
        int distance = Integer.MAX_VALUE;
        int currentFloor = elevator.getCurrentFloor();

        for (Stop stop : stops) {
            int currentDistance = Math.abs(
                    stop.getFloor() - currentFloor
            );

            if (currentDistance < distance) {
                distance = currentDistance;
                nearest = stop;
            }
        }

        if (nearest != null) {
            elevator.setDirection(
                    nearest.getFloor() > currentFloor
                            ? Elevator.Direction.UP
                            : Elevator.Direction.DOWN
            );
        }

        return nearest;
    }

    private static void moveToFloor(
            Elevator elevator, int targetFloor) {

        while (elevator.getCurrentFloor() != targetFloor) {
            synchronized (elevator) {
                if (targetFloor > elevator.getCurrentFloor()) {
                    elevator.setDirection(Elevator.Direction.UP);
                } else {
                    elevator.setDirection(Elevator.Direction.DOWN);
                }

                elevator.setStatus(Elevator.ElevatorStatus.MOVING);
                elevator.moveOneFloor();
                System.out.println(elevator.getStatusLine());
            }

            waitFor(FLOOR_TRAVEL_TIME);

            Stop intermediateStop;

            synchronized (elevator) {
                intermediateStop = elevator.getStopAtFloor(
                        elevator.getCurrentFloor()
                );
            }

            if (intermediateStop != null) {
                serveStop(elevator, intermediateStop);
            }
        }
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
