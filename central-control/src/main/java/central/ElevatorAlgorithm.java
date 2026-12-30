package central;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ElevatorAlgorithm {

    public static class Elevator {
        public enum Direction {
            UP,
            DOWN,
            IDLE
        }

        public enum ElevatorStatus {
            MOVING,
            STOPPED,
            IDLE
        }
    }

    // Χρόνοι κίνησης, ίδιοι με του ανελκυστήρα (κλάση Path):
    // 1,9 s ανά όροφο και 3 s ανά στάση (πόρτες ανοιχτές).
    private static final double TIME = 1.9;
    private static final double TIME_STOP = 3.0;

    // Όρια συστήματος
    public static final int MIN_ELEVATORS = 2;
    public static final int MAX_ELEVATORS = 20;
    public static final int MIN_FLOORS = 3;
    public static final int MAX_FLOORS = 200;

    public static final int DEFAULT_ELEVATOR_COUNT = 2;
    public static final int DEFAULT_FLOOR_COUNT = 3;

    private final int elevatorCount;
    private final int floorCount;

    // Κατάσταση ανελκυστήρων από REST
    private final int[] currentFloor;
    private final Elevator.Direction[] direction;
    private final Elevator.ElevatorStatus[] status;
    private final boolean[] initialized;

    // Ανελκυστήρες που δεν δέχτηκαν μια ανάθεση ή δεν απαντούν: δεν παίρνουν
    // άλλη μέχρι να απαντήσει το GET /status τους.
    private final boolean[] failed;

    // Εκκρεμείς στάσεις ανά ανελκυστήρα
    private final List<Set<Integer>> pendingStops;

    public ElevatorAlgorithm() {
        this(DEFAULT_ELEVATOR_COUNT, DEFAULT_FLOOR_COUNT);
    }

    public ElevatorAlgorithm(int elevatorCount, int floorCount) {

        if (elevatorCount < MIN_ELEVATORS || elevatorCount > MAX_ELEVATORS) {
            throw new IllegalArgumentException(
                    "Elevator count must be between "
                    + MIN_ELEVATORS + " and " + MAX_ELEVATORS);
        }

        if (floorCount < MIN_FLOORS || floorCount > MAX_FLOORS) {
            throw new IllegalArgumentException(
                    "Floor count must be between "
                    + MIN_FLOORS + " and " + MAX_FLOORS);
        }

        this.elevatorCount = elevatorCount;
        this.floorCount = floorCount;

        this.currentFloor = new int[elevatorCount];
        this.direction = new Elevator.Direction[elevatorCount];
        this.status = new Elevator.ElevatorStatus[elevatorCount];
        this.initialized = new boolean[elevatorCount];
        this.failed = new boolean[elevatorCount];

        this.pendingStops = new ArrayList<>(elevatorCount);

        for (int i = 0; i < elevatorCount; i++) {
            direction[i] = Elevator.Direction.IDLE;
            status[i] = Elevator.ElevatorStatus.IDLE;
            pendingStops.add(new LinkedHashSet<>());
        }
    }

    public int getElevatorCount() {
        return elevatorCount;
    }

    public int getFloorCount() {
        return floorCount;
    }

    public static class Assignment {

        private final int elevator;
        private final int startfloor;
        private final int destfloor;
        private final double arrivalTime;
        private final int requestId;

        public enum RequestStatus {
            WAITING,
            ASSIGNED,
            COMPLETED,
            CANCELLED,
            FAILED
        }

        public Assignment(
                int elevator,
                int startfloor,
                int destfloor,
                double arrivalTime,
                int requestId) {

            this.elevator = elevator;
            this.startfloor = startfloor;
            this.destfloor = destfloor;
            this.arrivalTime = arrivalTime;
            this.requestId = requestId;
        }

        public int getElevator() {
            return elevator;
        }

        public int getStartfloor() {
            return startfloor;
        }

        public int getDestfloor() {
            return destfloor;
        }

        public double getArrivalTime() {
            return arrivalTime;
        }

        public int getRequestId() {
            return requestId;
        }
    }

    // Δημιουργία νέου αιτήματος
    public synchronized List<Assignment> requestElevator(
            int userFloor, int destfloor, int id) {

        validateFloor(userFloor);
        validateFloor(destfloor);

        if (userFloor == destfloor) {
            throw new IllegalArgumentException(
                    "Start floor and destination floor must differ");
        }

        List<Assignment> assignments = new ArrayList<>();

        // Διατήρηση FIFO σειράς
        if (!WaitingQueue.EmptyQueue()) {

            WaitingQueue.Request request =
                    WaitingQueue.addRequest(userFloor, destfloor, id);

            if (request == null) {
                throw new IllegalStateException("Waiting queue is full");
            }

            return processWaitingQueue();
        }

        int selectedElevator = findBestElevator(userFloor, destfloor);

        // Δεν υπάρχει διαθέσιμος ανελκυστήρας
        if (selectedElevator == -1) {

            WaitingQueue.Request request =
                    WaitingQueue.addRequest(userFloor, destfloor, id);

            if (request == null) {
                throw new IllegalStateException("Waiting queue is full");
            }

            return assignments;
        }

        // Υπολογισμός πριν από την καταχώριση των νέων στάσεων
        double arrivalTime =
                calculateArrivalTime(selectedElevator, userFloor, destfloor);

        // Δέσμευση χωρητικότητας
        ElevatorAvailability.newEntrance(selectedElevator);

        // Καταχώριση στάσεων επιβάτη
        addPendingStop(selectedElevator, userFloor);
        addPendingStop(selectedElevator, destfloor);

        assignments.add(new Assignment(
                selectedElevator,
                userFloor,
                destfloor,
                arrivalTime,
                id));

        return assignments;
    }

    // Επιλογή ανελκυστήρα με τον μικρότερο χρόνο άφιξης
    private int findBestElevator(int userFloor, int destFloor) {

        int selectedElevator = -1;
        double minimumTime = Double.MAX_VALUE;

        for (int i = 0; i < elevatorCount; i++) {

            if (!initialized[i] || failed[i]) {
                continue;
            }

            if (!ElevatorAvailability.getAvailability(i)) {
                continue;
            }

            double arrivalTime =
                    calculateArrivalTime(i, userFloor, destFloor);

            boolean faster = arrivalTime < minimumTime;

            boolean tieButEmptier =
                    Double.compare(arrivalTime, minimumTime) == 0
                    && selectedElevator != -1
                    && ElevatorAvailability.getPeople(i)
                    < ElevatorAvailability.getPeople(selectedElevator);

            if (faster || tieButEmptier) {
                minimumTime = arrivalTime;
                selectedElevator = i;
            }
        }

        return selectedElevator;
    }

    // Επεξεργασία FIFO ουράς αναμονής
    public synchronized List<Assignment> processWaitingQueue() {

        List<Assignment> assignments = new ArrayList<>();

        while (!WaitingQueue.EmptyQueue()) {

            WaitingQueue.Request request = WaitingQueue.firstRequest();

            if (request == null) {
                break;
            }

            int startFloor = request.getStartfloor();
            int destFloor = request.getDestfloor();
            int id = request.getRequestId();

            int selectedElevator = findBestElevator(startFloor, destFloor);

            if (selectedElevator == -1) {
                break;
            }

            double arrivalTime =
                    calculateArrivalTime(selectedElevator, startFloor, destFloor);

            ElevatorAvailability.newEntrance(selectedElevator);

            addPendingStop(selectedElevator, startFloor);
            addPendingStop(selectedElevator, destFloor);

            assignments.add(new Assignment(
                    selectedElevator,
                    startFloor,
                    destFloor,
                    arrivalTime,
                    id));

            WaitingQueue.removeRequest();
        }

        return assignments;
    }

    // Αποβίβαση επιβάτη
    public synchronized List<Assignment> passengerExited(int elevator) {

        validateElevator(elevator);

        removePendingStop(elevator, currentFloor[elevator]);

        ElevatorAvailability.exitElevator(elevator);

        return processWaitingQueue();
    }

    // Ενημέρωση κατάστασης από REST
    public synchronized List<Assignment> updateElevatorState(
            int elevator,
            int floor,
            Elevator.Direction newDirection,
            Elevator.ElevatorStatus newStatus) {

        validateElevator(elevator);
        validateFloor(floor);

        if (newDirection == null || newStatus == null) {
            throw new IllegalArgumentException(
                    "Direction and status cannot be null");
        }

        currentFloor[elevator] = floor;
        direction[elevator] = newDirection;
        status[elevator] = newStatus;

        initialized[elevator] = true;

        if (newStatus == Elevator.ElevatorStatus.STOPPED
                || newStatus == Elevator.ElevatorStatus.IDLE) {

            removePendingStop(elevator, floor);
        }

        return processWaitingQueue();
    }

    // Νέα έκδοση ενημέρωσης κατάστασης με στάσεις από GET /status
    public synchronized List<Assignment> updateElevatorState(
            int elevator,
            int floor,
            Elevator.Direction newDirection,
            Elevator.ElevatorStatus newStatus,
            List<Integer> stops) {

        validateElevator(elevator);
        validateFloor(floor);

        if (newDirection == null || newStatus == null || stops == null) {
            throw new IllegalArgumentException(
                    "Direction, status and stops cannot be null");
        }

        // Έλεγχος όλων των ορόφων πριν από την ενημέρωση
        for (int stop : stops) {
            validateFloor(stop);
        }

        currentFloor[elevator] = floor;
        direction[elevator] = newDirection;
        status[elevator] = newStatus;
        initialized[elevator] = true;
        failed[elevator] = false;

        // Αντικατάσταση με τις πραγματικές στάσεις του REST
        pendingStops.get(elevator).clear();

        for (int stop : stops) {
            if (stop != floor) {
                pendingStops.get(elevator).add(stop);
            }
        }

        return processWaitingQueue();
    }

    // Υπολογισμός πραγματικότερου εκτιμώμενου χρόνου άφιξης
    // Υπολογισμός πραγματικότερου εκτιμώμενου χρόνου άφιξης
    public synchronized double calculateArrivalTime(
        int elevator, int userFloor) {

        validateElevator(elevator);
        validateFloor(userFloor);

        int elevatorFloor = currentFloor[elevator];

        // Ελεύθερος ανελκυστήρας, ή με ανοιχτές πόρτες στον όροφο του επιβάτη.
        // Αλλιώς οι ανοιχτές πόρτες δεν αλλάζουν τη διαδρομή που του μένει.
        if (direction[elevator] == Elevator.Direction.IDLE
            || (status[elevator] != Elevator.ElevatorStatus.MOVING
                && userFloor == elevatorFloor)) {

            int distance = Math.abs(elevatorFloor - userFloor);

            int stops = countStopsBetween(
                elevator, elevatorFloor, userFloor);

            return distance * TIME + stops * TIME_STOP;
        }

        // Κίνηση προς τα πάνω
        if (direction[elevator] == Elevator.Direction.UP) {

            // Ο επιβάτης βρίσκεται προς την τρέχουσα κατεύθυνση
            if (userFloor > elevatorFloor) {

                int distance = userFloor - elevatorFloor;

                int stops = countStopsBetween(
                    elevator, elevatorFloor, userFloor);

                return distance * TIME + stops * TIME_STOP;
            }

            // Πρέπει πρώτα να ολοκληρώσει την ανοδική διαδρομή
            int turnaround = findFarthestStop(elevator, true);

            int distance = (turnaround - elevatorFloor) + (turnaround - userFloor);

            int outboundStops = countStopsInDirection(
                elevator, elevatorFloor, turnaround, true);

            int returnStops = countStopsOnReturnRoute(
                elevator, turnaround, userFloor);

            return distance * TIME
                + (outboundStops + returnStops) * TIME_STOP;
        }

        // Κίνηση προς τα κάτω
        if (direction[elevator] == Elevator.Direction.DOWN) {

            // Ο επιβάτης βρίσκεται προς την τρέχουσα κατεύθυνση
            if (userFloor < elevatorFloor) {

                int distance = elevatorFloor - userFloor;

                int stops = countStopsBetween(
                    elevator, elevatorFloor, userFloor);

                return distance * TIME + stops * TIME_STOP;
            }

            // Πρέπει πρώτα να ολοκληρώσει την καθοδική διαδρομή
            int turnaround = findFarthestStop(elevator, false);

            int distance =
                (elevatorFloor - turnaround)
                + (userFloor - turnaround);

            int outboundStops = countStopsInDirection(
                elevator, elevatorFloor, turnaround, false);

            int returnStops = countStopsOnReturnRoute(
                elevator, turnaround, userFloor);

            return distance * TIME
                + (outboundStops + returnStops) * TIME_STOP;
        }

        return Math.abs(elevatorFloor - userFloor) * TIME;
    }

    // Χρόνος άφιξης μαζί με την κατεύθυνση του επιβάτη. Ο ανελκυστήρας
    // παίρνει στον δρόμο του μόνο όποιον πάει προς τα εκεί που κινείται.
    // Για τους άλλους μετρά και η διαδρομή μέχρι να γυρίσει.
    public synchronized double calculateArrivalTime(
            int elevator, int userFloor, int destFloor) {

        validateFloor(destFloor);
        double directTime = calculateArrivalTime(elevator, userFloor);

        int floor = currentFloor[elevator];
        boolean up = direction[elevator] == Elevator.Direction.UP;
        boolean sameDirection = (destFloor > userFloor) == up;
        boolean ahead = up ? userFloor > floor : userFloor < floor;
        boolean doorsOpenHere = userFloor == floor
                && status[elevator] != Elevator.ElevatorStatus.MOVING;

        if (direction[elevator] == Elevator.Direction.IDLE
                || (sameDirection && (ahead || doorsOpenHere))) {
            return directTime;
        }

        // Γυρίζει στην πιο μακρινή στάση, ή στον επιβάτη αν είναι πιο πέρα.
        int turnaround = findFarthestStop(elevator, up);
        turnaround = up
                ? Math.max(turnaround, userFloor)
                : Math.min(turnaround, userFloor);

        // Όποιος πάει προς την ίδια κατεύθυνση αλλά έμεινε πίσω περιμένει
        // και τη δεύτερη στροφή.
        int secondTurn = userFloor;
        if (sameDirection) {
            for (int stop : pendingStops.get(elevator)) {
                secondTurn = up
                        ? Math.min(secondTurn, stop)
                        : Math.max(secondTurn, stop);
            }
        }

        int distance = Math.abs(turnaround - floor)
                + Math.abs(turnaround - secondTurn)
                + Math.abs(secondTurn - userFloor);

        int low = Math.min(floor, Math.min(turnaround, secondTurn));
        int high = Math.max(floor, Math.max(turnaround, secondTurn));
        int stops = 0;

        for (int stop : pendingStops.get(elevator)) {
            if (stop >= low && stop <= high && stop != userFloor) {
                stops++;
            }
        }

        return distance * TIME + stops * TIME_STOP;
    }

    // Εύρεση τελευταίας προγραμματισμένης στάσης στην τρέχουσα κατεύθυνση
    private int findFarthestStop(int elevator, boolean upward) {

        int current = currentFloor[elevator];
        int farthest = current;

        for (int stop : pendingStops.get(elevator)) {

            if (upward && stop > current && stop > farthest) {
                farthest = stop;
            }

            if (!upward && stop < current && stop < farthest) {
                farthest = stop;
            }
        }

        return farthest;
    }
    
    // Στάσεις σε απευθείας διαδρομή
    private int countStopsBetween(
            int elevator, int fromFloor, int toFloor) {

        int min = Math.min(fromFloor, toFloor);
        int max = Math.max(fromFloor, toFloor);

        int count = 0;

        for (int stop : pendingStops.get(elevator)) {

            if (stop > min && stop < max) {
                count++;
            }
        }

        return count;
    }

    // Στάσεις στην αρχική κατεύθυνση κίνησης
    private int countStopsInDirection(
        int elevator,
        int current,
        int turnaround,
        boolean upward) {

        int count = 0;

        for (int stop : pendingStops.get(elevator)) {

            if (upward && stop > current && stop <= turnaround) {
                count++;
            }

            if (!upward && stop < current && stop >= turnaround) {
                count++;
            }
        }

        return count;
    }

    // Στάσεις σε διαδρομή που περιλαμβάνει αλλαγή κατεύθυνσης
    // Στάσεις στη διαδρομή επιστροφής μετά την αλλαγή κατεύθυνσης
    private int countStopsOnReturnRoute(
        int elevator,
        int turnaround,
        int userFloor) {

        int min = Math.min(turnaround, userFloor);
        int max = Math.max(turnaround, userFloor);

        int count = 0;

        for (int stop : pendingStops.get(elevator)) {

            if (stop > min && stop < max) {
                count++;
            }
        }

        return count;
    }
    // Προσθήκη εκκρεμούς στάσης
    public synchronized void addPendingStop(int elevator, int floor) {

        validateElevator(elevator);
        validateFloor(floor);

        if (floor != currentFloor[elevator]) {
            pendingStops.get(elevator).add(floor);
        }
    }

    // Αφαίρεση εκκρεμούς στάσης
    public synchronized void removePendingStop(int elevator, int floor) {

        validateElevator(elevator);
        validateFloor(floor);

        pendingStops.get(elevator).remove(floor);
    }

    // Πλήθος εκκρεμών στάσεων
    public synchronized int getPendingStopsCount(int elevator) {

        validateElevator(elevator);

        return pendingStops.get(elevator).size();
    }

    // Ανελκυστήρας που δεν απαντά στο GET /status
    public synchronized void elevatorNotAnswering(int elevator) {

        validateElevator(elevator);

        failed[elevator] = true;
    }

    // Χειρισμός αποτυχημένης ανάθεσης
    public synchronized Assignment.RequestStatus handleFailedAssignment(
            int elevator,
            int startFloor,
            int destFloor,
            int requestId,
            boolean requeue) {

        validateElevator(elevator);
        validateFloor(startFloor);
        validateFloor(destFloor);

        if (startFloor == destFloor) {
            throw new IllegalArgumentException(
                    "Start floor and destination floor must differ");
        }

        failed[elevator] = true;

        // Αφαίρεση των στάσεων της αποτυχημένης ανάθεσης
        removePendingStop(elevator, startFloor);
        removePendingStop(elevator, destFloor);

        // Αποδέσμευση της χωρητικότητας
        ElevatorAvailability.exitElevator(elevator);

        // Επαναφορά στην ουρά, εφόσον ζητείται
        if (requeue) {

            WaitingQueue.Request request =
                    WaitingQueue.addRequest(
                            startFloor, destFloor, requestId);

            if (request != null) {
                return Assignment.RequestStatus.WAITING;
            }
        }

        return Assignment.RequestStatus.FAILED;
    }

    // Επιστροφή τρέχοντος ορόφου
    public synchronized int getCurrentFloor(int elevator) {

        validateElevator(elevator);

        return currentFloor[elevator];
    }

    // Επιστροφή κατεύθυνσης
    public synchronized Elevator.Direction getDirection(int elevator) {

        validateElevator(elevator);

        return direction[elevator];
    }

    // Επιστροφή κατάστασης
    public synchronized Elevator.ElevatorStatus getStatus(int elevator) {

        validateElevator(elevator);

        return status[elevator];
    }

    // Έλεγχος εγκυρότητας ανελκυστήρα
    private void validateElevator(int elevator) {

        if (elevator < 0 || elevator >= elevatorCount) {
            throw new IllegalArgumentException(
                    "Invalid elevator index: " + elevator);
        }
    }

    // Έλεγχος εγκυρότητας ορόφου
    private void validateFloor(int floor) {

        if (floor < 0 || floor >= floorCount) {
            throw new IllegalArgumentException(
                    "Invalid floor: " + floor);
        }
    }
}
