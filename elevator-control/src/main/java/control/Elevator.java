import java.util.ArrayList;
import java.util.List;
public class Elevator {

    public enum Direction {
        UP, DOWN, NONE
    }

    public enum ElevatorStatus {
        IDLE, MOVING, DOORS_OPEN 
    }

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

    // Αρχικοποίηση ανελκυστήρα
    public Elevator(int elevatorId) {
        this.elevatorId = elevatorId;

        if (elevatorId == 0) {
            this.elevatorName = "A";
        } else if (elevatorId == 1) {
            this.elevatorName = "B";
        } else {
            throw new IllegalArgumentException("Invalid elevator ID");
        }

        this.currentFloor = 0;
        this.minFloor = 0;
        this.maxFloor = 2;

        this.direction = Direction.NONE;
        this.status = ElevatorStatus.IDLE;
        this.doors = DoorState.CLOSED;

        this.capacity = 12;
        this.onboard = new ArrayList<>();
        this.stops = new ArrayList<>();
    }

    // Getters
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

    public List<String> getOnboard() {
        return new ArrayList<>(onboard);
    }

    public List<Stop> getStops() {
        return new ArrayList<>(stops);
    }

    public String getTimestamp() {
        return java.time.Instant.now().toString();
    }
     
    public String getElevatorState() {
        return "Elevator: " + elevatorId
                + ", Floor: " + currentFloor
                + ", Direction: " + direction
                + ", Status: " + status;
    }

    // Προσθήκη επιβάτη
    public void addPassenger(String requestId) {
        onboard.add(requestId);
    }

    // Αφαίρεση επιβάτη
    public void removePassenger(String requestId) {
        onboard.remove(requestId);
    }

    // Προσθήκη στάσης
    public void addStop(Stop newStop) {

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

        sortStops();

        for (int i = 0; i < stops.size() - 1; i++) {
            for (int j = i + 1; j < stops.size(); j++) {

                if (stops.get(i).getFloor() > stops.get(j).getFloor()) {

                    Stop temp = stops.get(i);
                    stops.set(i, stops.get(j));
                    stops.set(j, temp);
                }
            }
        }
    }

    // Αφαίρεση στάσης
    public void removeStop(Stop stop) {
        stops.remove(stop);
    }

    public Stop getStopAtFloor(int floor) {

        for (Stop stop : stops) {
            if (stop.getFloor() == floor) {
                return stop;
            }
        }

        return null;
    }

    // Setters
    public void setCurrentFloor(int currentFloor) {
        if (currentFloor < minFloor) {
            throw new IllegalArgumentException("Invalid floor");
        }
        if (currentFloor > maxFloor) {
            throw new IllegalArgumentException("Invalid floor");
        }

        this.currentFloor = currentFloor;
    }

    public void setDirection(Direction direction) {
        if (direction == null) {
            throw new IllegalArgumentException("Direction cannot be null");
        }

        this.direction = direction;
    }

    public void setStatus(ElevatorStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Status cannot be null");
        }

        this.status = status;
    }

    public void setDoors(DoorState doors) {
        if (doors == null) {
            throw new IllegalArgumentException("Door state cannot be null");
        }
        this.doors = doors;
    }

    public void moveOneFloor() {
        if (doors == DoorState.OPEN) {
        return;
        }
        if (direction == Direction.UP) {
            setCurrentFloor(currentFloor + 1);
        } else if (direction == Direction.DOWN) {
            setCurrentFloor(currentFloor - 1);
        }
    }   

}
