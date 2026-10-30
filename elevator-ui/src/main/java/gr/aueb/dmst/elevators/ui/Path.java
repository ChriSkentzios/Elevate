public class Path {
    public static void executeRoute(int elevateId, int route) {

        Elevator elevator;

        if (elevateId == 1) {
            elevator = ElevatorRoute.A;
        } else if (elevateId == 2) {
            elevator = ElevatorRoute.B;
        } else {
            return;
        }

        elevator.setStatus(Elevator.ElevatorStatus.MOVING);

        if (route > 0) {
            elevator.setDirection(Elevator.Direction.UP);
        } else if (route < 0) {
            elevator.setDirection(Elevator.Direction.DOWN);
        } else {
            elevator.setDirection(Elevator.Direction.IDLE);
        }

        int floorsMoved = 0;

        while (floorsMoved != route) {
            if (route > 0) {
                elevator.setCurrentFloor(elevator.getCurrentFloor() + 1);
                floorsMoved++;
            } else if (route < 0) {
                elevator.setCurrentFloor(elevator.getCurrentFloor() - 1);
                floorsMoved--;
            }
        }
        elevator.setDirection(Elevator.Direction.IDLE);
        elevator.setStatus(Elevator.ElevatorStatus.IDLE);
    }
}
