public class Path {
    public static void executeRoute(int elevateId, int route) {

        Elevator elevator;

        if (elevateId == 0) {
            elevator = ElevatorRoute.A;
        } else if (elevateId == 1) {
            elevator = ElevatorRoute.B;
        } else {
            return;
        }

        // ο ανελκυστήρας ξεκινά την κίνηση του
        elevator.setStatus(Elevator.ElevatorStatus.MOVING);

        if (route > 0) {
            elevator.setDirection(Elevator.Direction.UP);
        } else if (route < 0) {
            elevator.setDirection(Elevator.Direction.DOWN);
        } else {
            elevator.setDirection(Elevator.Direction.NONE);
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

            // έλεγχος αν υπάρχει στάση στον τρέχοντα όροφο
            Stop stop = elevator.getStopAtFloor(elevator.getCurrentFloor());

            if (stop != null) {
                serveStop(elevator, stop);
            }

        }

        // ολοκλήρωση διαδρομής
        elevator.setDirection(Elevator.Direction.NONE);
        elevator.setStatus(Elevator.ElevatorStatus.IDLE);
    }

    // εξυπηρέτηση στάσης
    private static void serveStop(Elevator elevator, Stop stop) {

        // Άνοιγμα θυρών
        elevator.setStatus(Elevator.ElevatorStatus.DOORS_OPEN);
        elevator.setDoors(Elevator.DoorState.OPEN);

        // Αποβίβαση επιβατών
        for (String requestId : stop.getDropOff()) {
            elevator.removePassenger(requestId);
        }

        // Επιβίβαση επιβατών
        for (String requestId : stop.getPickUp()) {
            elevator.addPassenger(requestId);
        }

        // Κλείσιμο θυρών
        elevator.setDoors(Elevator.DoorState.CLOSED);

        // Αφαίρεση εξυπηρετημένης στάσης
        elevator.removeStop(stop);
        if (elevator.getStops().isEmpty()) {
            elevator.setStatus(Elevator.ElevatorStatus.IDLE);
        } else {
            elevator.setStatus(Elevator.ElevatorStatus.MOVING);
        }

    }
}
