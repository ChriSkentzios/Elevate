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

    // 3.1: 1.9 s ανά όροφο + χρόνος ανά στάση για κάθε στάση που μένει
    private static final double SECONDS_PER_FLOOR = 1.9;
    private static final double SECONDS_PER_STOP = 4.8;

    // Όρια του μαθήματος: 2 έως 20 ανελκυστήρες, 3 έως 200 όροφοι.
    public static final int MIN_ELEVATORS = 2;
    public static final int MAX_ELEVATORS = 20;
    public static final int MIN_FLOORS = 3;
    public static final int MAX_FLOORS = 200;

    // Προεπιλογή, ίδια με πριν: 2 ανελκυστήρες, 3 όροφοι (0-2).
    public static final int DEFAULT_ELEVATOR_COUNT = 2;
    public static final int DEFAULT_FLOOR_COUNT = 3;

    private final int elevatorCount;
    private final int floorCount;

    // Λήψη κατάστασης ανελκυστήρων από REST (/status & events)
    private final int[] currentFloor;
    private final Elevator.Direction[] direction;
    private final Elevator.ElevatorStatus[] status;
    private final boolean[] initialized;

    // Εκκρεμείς στάσεις ανά ανελκυστήρα για τον υπολογισμό χρόνου (3.1)
    private final List<Set<Integer>> pendingStops;

    public ElevatorAlgorithm() {
        this(DEFAULT_ELEVATOR_COUNT, DEFAULT_FLOOR_COUNT);
    }

    // Κτίριο με elevatorCount ανελκυστήρες και floorCount ορόφους (0 έως floorCount - 1).
    public ElevatorAlgorithm(int elevatorCount, int floorCount) {

        if (elevatorCount < MIN_ELEVATORS || elevatorCount > MAX_ELEVATORS) {
            throw new IllegalArgumentException("Elevator count must be between "
                    + MIN_ELEVATORS + " and " + MAX_ELEVATORS);
        }

        if (floorCount < MIN_FLOORS || floorCount > MAX_FLOORS) {
            throw new IllegalArgumentException("Floor count must be between "
                    + MIN_FLOORS + " and " + MAX_FLOORS);
        }

        this.elevatorCount = elevatorCount;
        this.floorCount = floorCount;

        this.currentFloor = new int[elevatorCount];
        this.direction = new Elevator.Direction[elevatorCount];
        this.status = new Elevator.ElevatorStatus[elevatorCount];
        this.initialized = new boolean[elevatorCount];
        this.pendingStops = new ArrayList<>(elevatorCount);

        for (int i = 0; i < elevatorCount; i++) {
            this.direction[i] = Elevator.Direction.IDLE;
            this.status[i] = Elevator.ElevatorStatus.IDLE;
            this.pendingStops.add(new LinkedHashSet<>());
        }
    }

    // Πόσοι ανελκυστήρες και πόσοι όροφοι (0 έως getFloorCount() - 1).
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
            FAILED // 3.3: Αίτημα που η ανάθεσή του απέτυχε
        }

        public Assignment(int elevator, int startfloor, int destfloor, double arrivalTime, int requestId) {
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

    public synchronized List<Assignment> requestElevator(int userFloor, int destfloor, int id) {

        validateFloor(userFloor);
        validateFloor(destfloor);

        if (userFloor == destfloor) {
            throw new IllegalArgumentException("Start floor and destination floor must differ");
        }

        List<Assignment> assignments = new ArrayList<>();

        // σειρά FIFO για ουρά: αν περιμένουν ήδη αιτήματα, το νέο μπαίνει
        // στο τέλος της ουράς και εξυπηρετείται με τη σειρά του, όχι πριν
        // από αυτά. Επιστρέφονται οι αναθέσεις όσων εξυπηρετήθηκαν τώρα.
        if (!WaitingQueue.EmptyQueue()) {

            WaitingQueue.Request request = WaitingQueue.addRequest(userFloor, destfloor, id);

            if (request == null) {
                throw new IllegalStateException("Waiting queue is full");
            }

            return processWaitingQueue();
        }

        int selectedElevator = findBestElevator(userFloor);

        // Αν δεν υπάρχει διαθέσιμος ανελκυστήρας, το αίτημα προστίθεται στην ουρά
        if (selectedElevator == -1) {
            WaitingQueue.Request request = WaitingQueue.addRequest(userFloor, destfloor, id);

            if (request == null) {
                throw new IllegalStateException("Waiting queue is full");
            }

            return assignments;
        }

        // δέσμευση χωρητικότητας ανελκυστήρα & καταγραφή στάσεων
        
        // Υπολογισμός χρόνου άφιξης ΠΡΙΝ προστεθούν οι νέες στάσεις
        double arrivalTime = calculateArrivalTime(selectedElevator, userFloor);

        // Δέσμευση χωρητικότητας ανελκυστήρα
        ElevatorAvailability.newEntrance(selectedElevator);

        // Καταγραφή νέων στάσεων
        addPendingStop(selectedElevator, userFloor);
        addPendingStop(selectedElevator, destfloor);

        assignments.add(new Assignment(
        selectedElevator,
        userFloor,
        destfloor,
        arrivalTime,
        id
        ));


        return assignments;
    }

    // Επιλογή του διαθέσιμου ανελκυστήρα με τον μικρότερο εκτιμώμενο χρόνο άφιξης
    private int findBestElevator(int userFloor) {

        int selectedElevator = -1;
        double minimumTime = Double.MAX_VALUE;

        for (int i = 0; i < elevatorCount; i++) {

            if (!initialized[i]) {
                continue;
            }

            if (!ElevatorAvailability.getAvailability(i)) {
                continue;
            }

            double arrivalTime = calculateArrivalTime(i, userFloor);

            // Σε ισοπαλία χρόνου κερδίζει όποιος έχει λιγότερους επιβάτες,
            // αλλιώς ο πρώτος ανελκυστήρας τα παίρνει όλα.
            boolean faster = arrivalTime < minimumTime;
            boolean tieButEmptier = arrivalTime == minimumTime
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

    // Επεξεργασία αιτημάτων ουράς αναμονής
    public synchronized List<Assignment> processWaitingQueue() {

        List<Assignment> assignments = new ArrayList<>();

        while (!WaitingQueue.EmptyQueue()) {

            WaitingQueue.Request request = WaitingQueue.firstRequest();

            if (request == null) {
                break;
            }

            int startFloor = request.getStartfloor();
            int destfloor = request.getDestfloor();
            int selectedElevator = findBestElevator(startFloor);
            int id = request.getRequestId();

            // Το αίτημα παραμένει στην ουρά αν δεν υπάρχει διαθέσιμος ανελκυστήρας
            if (selectedElevator == -1) {
                break;
            }

            
            // Υπολογισμός χρόνου άφιξης πριν προστεθούν οι νέες στάσεις
            double arrivalTime = calculateArrivalTime(selectedElevator, startFloor);

            // Δέσμευση χωρητικότητας
            ElevatorAvailability.newEntrance(selectedElevator);

            // Καταγραφή στάσεων
            addPendingStop(selectedElevator, startFloor);
            addPendingStop(selectedElevator, destfloor);

            assignments.add(new Assignment(
            selectedElevator,
            startFloor,
            destfloor,
            arrivalTime,
            id
            ));

            // Αφαίρεση μετά την επιτυχημένη ανάθεση
            WaitingQueue.removeRequest();

        }

        return assignments;
    }

    // Αποβίβαση επιβάτη / ολοκλήρωση στάσης στον τρέχοντα όροφο
    public synchronized List<Assignment> passengerExited(int elevator) {

        validateElevator(elevator);

        removePendingStop(elevator, currentFloor[elevator]);
        ElevatorAvailability.exitElevator(elevator);

        return processWaitingQueue();
    }

    // Ενημέρωση κατάστασης ανελκυστήρα μέσω REST (π.χ. από GET /status)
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

        if (newStatus == Elevator.ElevatorStatus.STOPPED || newStatus == Elevator.ElevatorStatus.IDLE) {
            removePendingStop(elevator, floor);
        }

        return processWaitingQueue();
    }

    // 3.1: 1.9 s ανά όροφο + χρόνος ανά στάση για κάθε στάση που μένει
    public synchronized double calculateArrivalTime(int elevator, int userFloor) {

        validateElevator(elevator);
        validateFloor(userFloor);

        int floorDistance = Math.abs(userFloor - currentFloor[elevator]);
        int remainingStops = countRemainingStopsToward(elevator, userFloor);

        return (floorDistance * SECONDS_PER_FLOOR) + (remainingStops * SECONDS_PER_STOP);
    }

    public synchronized void addPendingStop(int elevator, int floor) {
        validateElevator(elevator);
        validateFloor(floor);

        if (floor != currentFloor[elevator]) {
            pendingStops.get(elevator).add(floor);
        }
    }

    public synchronized void removePendingStop(int elevator, int floor) {
        validateElevator(elevator);
        validateFloor(floor);

        pendingStops.get(elevator).remove(floor);
    }

    public synchronized int getPendingStopsCount(int elevator) {
        validateElevator(elevator);
        return pendingStops.get(elevator).size();
    }

    private int countRemainingStopsToward(int elevator, int userFloor) {
        int current = currentFloor[elevator];
        int min = Math.min(current, userFloor);
        int max = Math.max(current, userFloor);

        int count = 0;
        for (int stopFloor : pendingStops.get(elevator)) {
            if (stopFloor != current && stopFloor >= min && stopFloor <= max) {
                count++;
            }
        }
        return count;
    }

    // 3.3: Χειρισμός αποτυχημένης ανάθεσης — επαναφορά στην ουρά ή κατάσταση FAILED
    public synchronized Assignment.RequestStatus handleFailedAssignment(
            int elevator,
            int startFloor,
            int destFloor,
            int requestId,
            boolean requeue) {

        validateElevator(elevator);
        validateFloor(startFloor);
        validateFloor(destFloor);

        removePendingStop(elevator, startFloor);
        removePendingStop(elevator, destFloor);
        ElevatorAvailability.exitElevator(elevator);

        if (requeue) {
            WaitingQueue.Request reAdded = WaitingQueue.addRequest(startFloor, destFloor, requestId);
            if (reAdded != null) {
                return Assignment.RequestStatus.WAITING;
            }
        }

        return Assignment.RequestStatus.FAILED;
    }

    private void validateElevator(int elevator) {
        if (elevator < 0 || elevator >= elevatorCount) {
            throw new IllegalArgumentException("Invalid elevator index: " + elevator);
        }
    }

    private void validateFloor(int floor) {
        if (floor < 0 || floor >= floorCount) {
            throw new IllegalArgumentException("Invalid floor: " + floor);
        }
    }

}
