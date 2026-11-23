public class Path {

    /**
     * Εκτελεί μια διαδρομή για τον ανελκυστήρα
     * που έχει επιλεγεί από το κεντρικό σύστημα.
     */
    public static void executeRoute(
            Elevator elevator, int startFloor, int destFloor) {

        // Έλεγχος ανελκυστήρα.
        if (elevator == null) {
            throw new IllegalArgumentException(
                    "Elevator cannot be null");
        }

        // Έλεγχος αν ο ανελκυστήρας είναι διαθέσιμος.
        if (elevator.getStatus() != Elevator.ElevatorStatus.IDLE
                || elevator.getDoors() != Elevator.DoorState.CLOSED) {
            throw new IllegalStateException(
                    "Elevator is not available");
        }

        // Έλεγχος εγκυρότητας ορόφων.
        if (startFloor < elevator.getMinFloor()
                || startFloor > elevator.getMaxFloor()
                || destFloor < elevator.getMinFloor()
                || destFloor > elevator.getMaxFloor()
                || startFloor == destFloor) {
            throw new IllegalArgumentException("Invalid floors");
        }

        // Έλεγχος ύπαρξης στάσης παραλαβής.
        Stop pickupStop = elevator.getStopAtFloor(startFloor);

        if (pickupStop == null || pickupStop.getPickUp().isEmpty()) {
            throw new IllegalArgumentException(
                    "No pickup request at start floor");
        }

        // Έλεγχος ύπαρξης στάσης προορισμού.
        Stop destinationStop = elevator.getStopAtFloor(destFloor);

        if (destinationStop == null) {
            throw new IllegalArgumentException(
                    "No destination stop found");
        }

        // Έλεγχος ότι κάθε επιβάτης έχει αντίστοιχο προορισμό.
        for (String requestId : pickupStop.getPickUp()) {

            if (!destinationStop.getDropOff().contains(requestId)) {
                throw new IllegalArgumentException(
                        "Missing destination for passenger: " + requestId);
            }
        }

        // Μετακίνηση προς τον όροφο παραλαβής.
        moveToFloor(elevator, startFloor);

        // Επιβίβαση επιβατών.
        serveStop(elevator, pickupStop);

        // Μετακίνηση προς τον όροφο προορισμού.
        moveToFloor(elevator, destFloor);

        // Αποβίβαση επιβατών.
        serveStop(elevator, destinationStop);

        // Ολοκλήρωση διαδρομής.
        elevator.setDirection(Elevator.Direction.IDLE);
        elevator.setStatus(Elevator.ElevatorStatus.IDLE);
    }


    /**
     * Μετακινεί τον ανελκυστήρα προς έναν συγκεκριμένο όροφο.
     */
    private static void moveToFloor(
            Elevator elevator, int targetFloor) {

        // Καθορισμός κατεύθυνσης.
        if (targetFloor > elevator.getCurrentFloor()) {
            elevator.setDirection(Elevator.Direction.UP);

        } else if (targetFloor < elevator.getCurrentFloor()) {
            elevator.setDirection(Elevator.Direction.DOWN);

        } else {
            elevator.setDirection(Elevator.Direction.IDLE);
            return;
        }

        elevator.setStatus(Elevator.ElevatorStatus.MOVING);

        // Μετακίνηση κατά έναν όροφο κάθε φορά.
        while (elevator.getCurrentFloor() != targetFloor) {

            elevator.moveOneFloor();

            // Έλεγχος για ενδιάμεση στάση.
            if (elevator.getCurrentFloor() != targetFloor) {

                Stop stop = elevator.getStopAtFloor(
                        elevator.getCurrentFloor());

                if (stop != null) {
                    serveStop(elevator, stop);

                    // Συνέχιση της κίνησης μετά την ενδιάμεση στάση.
                    elevator.setStatus(Elevator.ElevatorStatus.MOVING);
                }
            }
        }
    }


    /**
     * Εξυπηρετεί μια στάση:
     * ανοίγει τις πόρτες, αποβιβάζει και επιβιβάζει επιβάτες
     * και στη συνέχεια κλείνει τις πόρτες.
     */
    private static void serveStop(Elevator elevator, Stop stop) {

        // Άνοιγμα θυρών.
        elevator.setStatus(Elevator.ElevatorStatus.DOORS_OPEN);
        elevator.setDoors(Elevator.DoorState.OPEN);

        // Αποβίβαση επιβατών.
        for (String requestId : stop.getDropOff()) {
            elevator.removePassenger(requestId);
        }

        // Επιβίβαση επιβατών.
        for (String requestId : stop.getPickUp()) {
            elevator.addPassenger(requestId);
        }

        // Κλείσιμο θυρών.
        elevator.setDoors(Elevator.DoorState.CLOSED);

        // Αφαίρεση της στάσης από το πρόγραμμα.
        elevator.removeStop(stop);
    }
}
