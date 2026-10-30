import java.util.ArrayList;
import java.util.List;
public class Elevator {

    public enum Direction {
        UP, DOWN, IDLE
    }

    public enum ElevatorStatus {
        IDLE, MOVING, SERVICING_STOP
    }

    private final int elevatorId;
    private int currentFloor;
    private final int minFloor;
    private final int maxFloor;

    private Direction direction;
    private ElevatorStatus status;

    private final java.util.List<Integer> pendingStops;

    // Αρχικοποίηση ανελκυστήρα
    public Elevator(int elevatorId) {
        this.elevatorId = elevatorId;
        this.currentFloor = 0;
        this.minFloor = 0;
        this.maxFloor = 2;

        this.direction = Direction.IDLE;
        this.status = ElevatorStatus.IDLE;

        this.pendingStops = new java.util.ArrayList<>();
    }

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

    public int getMinFloor() {
        return minFloor;
    }

    public int getMaxFloor() {
        return maxFloor;
    }

    public List<Integer> getPendingStops() {
        return new ArrayList<>(pendingStops);
    }
     
    public String getElevatorState() {
        return "Elevator: " + elevatorId
                + ", Floor: " + currentFloor
                + ", Direction: " + direction
                + ", Status: " + status;
    }

    public void setCurrentFloor(int currentFloor) {
        this.currentFloor = currentFloor;
    }
    public void setDirection(Direction direction) {
        this.direction = direction;
    }

    public void setStatus(ElevatorStatus status) {
        this.status = status;
    }
}