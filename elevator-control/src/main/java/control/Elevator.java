package control;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Αναπαριστά έναν ανελκυστήρα και διαχειρίζεται
 * τα χαρακτηριστικά, την κατάστασή του, τους επιβάτες
 * και τις προγραμματισμένες στάσεις του.
 */
public class Elevator {

    // Οι πιθανές κατευθύνσεις κίνησης.
    public enum Direction {
        UP, DOWN, IDLE
    }

    // Οι πιθανές καταστάσεις λειτουργίας.
    public enum ElevatorStatus {
        IDLE, MOVING, DOORS_OPEN
    }

    // Οι πιθανές καταστάσεις των θυρών.
    public enum DoorState {
        OPEN, CLOSED
    }

    private final int elevatorId;
    private final String elevatorName;

    private int currentFloor;

    private final int minFloor;
    private final int maxFloor;

    private Direction direction;
    private ElevatorStatus status;
    private DoorState doors;

    private final int capacity;

    private final List<String> onboard;
    private final List<Stop> stops;

    /**
     * Δημιουργεί έναν ανελκυστήρα με συγκεκριμένες παραμέτρους.
     */
    public Elevator(String elevatorName, int minFloor,
                    int maxFloor, int capacity) {

        // Ένα κεφαλαίο γράμμα από A έως T: έως 20 ανελκυστήρες.
        if (elevatorName == null || !elevatorName.matches("[A-T]")) {
            throw new IllegalArgumentException("Invalid elevator name");
        }

        if (minFloor >= maxFloor) {
            throw new IllegalArgumentException("Invalid floor range");
        }

        if (capacity <= 0) {
            throw new IllegalArgumentException("Invalid capacity");
        }

        this.elevatorName = elevatorName;
        // Η θέση του γράμματος: A -> 0, B -> 1, ..., T -> 19.
        this.elevatorId = elevatorName.charAt(0) - 'A';

        this.minFloor = minFloor;
        this.maxFloor = maxFloor;
        this.capacity = capacity;

        this.currentFloor = minFloor;

        this.direction = Direction.IDLE;
        this.status = ElevatorStatus.IDLE;
        this.doors = DoorState.CLOSED;

        this.onboard = new ArrayList<>();
        this.stops = new ArrayList<>();
    }

    // -------------------- GETTERS --------------------

    public int getCurrentFloor() {
        return currentFloor;
    }

    public Direction getDirection() {
        return direction;
    }

    public ElevatorStatus getStatus() {
        return status;
    }

    public int getElevatorId() {
        return elevatorId;
    }

    public String getElevatorName() {
        return elevatorName;
    }

    public int getMinFloor() {
        return minFloor;
    }

    public int getMaxFloor() {
        return maxFloor;
    }

    public DoorState getDoors() {
        return doors;
    }

    public int getLoad() {
        return onboard.size();
    }

    public int getCapacity() {
        return capacity;
    }

    // Επιστρέφει αντίγραφο της λίστας επιβατών.
    public List<String> getOnboard() {
        return new ArrayList<>(onboard);
    }

    // Επιστρέφει αντίγραφο της λίστας στάσεων.
    public List<Stop> getStops() {
        return new ArrayList<>(stops);
    }

    // Επιστρέφει την τρέχουσα χρονική στιγμή.
    public String getTimestamp() {
        return java.time.Instant.now().toString();
    }

    // Επιστρέφει συνοπτικά την κατάσταση του ανελκυστήρα.
    public String getElevatorState() {
        return "Elevator: " + elevatorName
                + ", Floor: " + currentFloor
                + ", Direction: " + direction
                + ", Status: " + status
                + ", Doors: " + doors
                + ", Load: " + getLoad() + "/" + capacity;
    }

    // Μια γραμμή για την κονσόλα, π.χ. "A | όροφος 4 | UP | στάσεις: 6, 9".
    // Πρώτα οι στάσεις προς τα εκεί που κινείται, μετά της επιστροφής.
    public String getStatusLine() {
        String state = status == ElevatorStatus.MOVING
                ? direction.toString()
                : status.toString();

        List<Integer> ahead = new ArrayList<>();
        List<Integer> behind = new ArrayList<>();

        for (Stop stop : stops) {
            boolean isAhead = direction == Direction.DOWN
                    ? stop.getFloor() <= currentFloor
                    : stop.getFloor() >= currentFloor;
            (isAhead ? ahead : behind).add(stop.getFloor());
        }

        Comparator<Integer> nearestFirst = Comparator.comparingInt(
                floor -> Math.abs(floor - currentFloor));
        ahead.sort(nearestFirst);
        behind.sort(nearestFirst);
        ahead.addAll(behind);

        String floors = ahead.isEmpty()
                ? "-"
                : ahead.toString().replaceAll("[\\[\\]]", "");

        return elevatorName + " | όροφος " + currentFloor
                + " | " + state + " | στάσεις: " + floors;
    }

    // -------------------- PASSENGERS --------------------

    // Προσθέτει έναν επιβάτη.
    public void addPassenger(String requestId) {

        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("Invalid request ID");
        }

        if (onboard.contains(requestId)) {
            throw new IllegalArgumentException("Passenger already onboard");
        }

        if (onboard.size() >= capacity) {
            throw new IllegalStateException("Elevator capacity exceeded");
        }

        onboard.add(requestId);
    }

    // Αφαιρεί έναν επιβάτη.
    public void removePassenger(String requestId) {

        if (!onboard.contains(requestId)) {
            throw new IllegalArgumentException("Passenger not onboard");
        }

        onboard.remove(requestId);
    }

    // -------------------- STOPS --------------------

    /**
     * Προσθέτει μια στάση.
     * Αν υπάρχει ήδη στάση στον ίδιο όροφο,
     * συνδυάζει τα αιτήματα επιβίβασης και αποβίβασης.
     */
    public void addStop(Stop newStop) {

        if (newStop == null) {
            throw new IllegalArgumentException("Stop cannot be null");
        }

        if (newStop.getFloor() < minFloor
                || newStop.getFloor() > maxFloor) {
            throw new IllegalArgumentException("Invalid stop floor");
        }

        Stop existingStop = getStopAtFloor(newStop.getFloor());

        if (existingStop != null) {

            for (String requestId : newStop.getPickUp()) {
                existingStop.addPickUp(requestId);
            }

            for (String requestId : newStop.getDropOff()) {
                existingStop.addDropOff(requestId);
            }

        } else {
            stops.add(newStop);
        }
    }

    // Αφαιρεί μια στάση.
    public void removeStop(Stop stop) {
        stops.remove(stop);
    }

    // Αναζητά στάση σε συγκεκριμένο όροφο.
    public Stop getStopAtFloor(int floor) {

        for (Stop stop : stops) {
            if (stop.getFloor() == floor) {
                return stop;
            }
        }

        return null;
    }

    // -------------------- SETTERS --------------------

    // Αλλάζει τον τρέχοντα όροφο.
    public void setCurrentFloor(int currentFloor) {

        if (currentFloor < minFloor || currentFloor > maxFloor) {
            throw new IllegalArgumentException("Invalid floor");
        }

        this.currentFloor = currentFloor;
    }

    // Ξεκινά από την αρχή (POST /reset): χωρίς επιβάτες και στάσεις,
    // ακίνητος στον κατώτερο όροφο με κλειστές πόρτες, όπως μόλις
    // δημιουργήθηκε.
    public void reset() {
        onboard.clear();
        stops.clear();

        this.currentFloor = minFloor;
        this.direction = Direction.IDLE;
        this.status = ElevatorStatus.IDLE;
        this.doors = DoorState.CLOSED;
    }

    // Αλλάζει την κατεύθυνση.
    public void setDirection(Direction direction) {

        if (direction == null) {
            throw new IllegalArgumentException("Direction cannot be null");
        }

        this.direction = direction;
    }

    // Αλλάζει την κατάσταση λειτουργίας.
    public void setStatus(ElevatorStatus status) {

        if (status == null) {
            throw new IllegalArgumentException("Status cannot be null");
        }

        if (status == ElevatorStatus.MOVING
                && doors == DoorState.OPEN) {
            throw new IllegalStateException(
                    "Cannot move while doors are open");
        }

        this.status = status;
    }

    // Αλλάζει την κατάσταση των θυρών.
    public void setDoors(DoorState doors) {

        if (doors == null) {
            throw new IllegalArgumentException("Door state cannot be null");
        }

        if (doors == DoorState.OPEN
                && status == ElevatorStatus.MOVING) {
            throw new IllegalStateException(
                    "Cannot open doors while moving");
        }

        this.doors = doors;
    }

    // -------------------- MOVEMENT --------------------

    /**
     * Μετακινεί τον ανελκυστήρα κατά έναν όροφο.
     */
    public void moveOneFloor() {

        // Δεν επιτρέπεται κίνηση με ανοιχτές πόρτες.
        if (doors == DoorState.OPEN) {
            throw new IllegalStateException(
                    "Cannot move with open doors");
        }

        // Ο ανελκυστήρας πρέπει να βρίσκεται σε κίνηση.
        if (status != ElevatorStatus.MOVING) {
            throw new IllegalStateException(
                    "Elevator is not moving");
        }

        if (direction == Direction.UP) {

            if (currentFloor >= maxFloor) {
                throw new IllegalStateException(
                        "Maximum floor reached");
            }

            setCurrentFloor(currentFloor + 1);

        } else if (direction == Direction.DOWN) {

            if (currentFloor <= minFloor) {
                throw new IllegalStateException(
                        "Minimum floor reached");
            }

            setCurrentFloor(currentFloor - 1);

        } else {
            throw new IllegalStateException(
                    "Elevator has no movement direction");
        }
    }
}
