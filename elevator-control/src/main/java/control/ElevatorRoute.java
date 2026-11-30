package control;

public class ElevatorRoute {

    public static Elevator A = new Elevator("A", 0, 2, 12);
    public static Elevator B = new Elevator("B", 0, 2, 12);

    public static void main(String[] args) {
        System.out.println("Elevator control system started.");

        showStatus(A);
        showStatus(B);
    }

    // Καταχωρίζει ένα νέο αίτημα στον επιλεγμένο ανελκυστήρα.
    public static void assignRoute(
            String elevatorName,
            int startFloor,
            int destFloor,
            String requestId) {

        Elevator selectedElevator;

        if ("A".equalsIgnoreCase(elevatorName)) {
            selectedElevator = A;
        } else if ("B".equalsIgnoreCase(elevatorName)) {
            selectedElevator = B;
        } else {
            throw new IllegalArgumentException(
                    "Unknown elevator: " + elevatorName
            );
        }

        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException(
                    "Request ID cannot be empty"
            );
        }

        if (startFloor < selectedElevator.getMinFloor()
                || startFloor > selectedElevator.getMaxFloor()
                || destFloor < selectedElevator.getMinFloor()
                || destFloor > selectedElevator.getMaxFloor()) {

            throw new IllegalArgumentException(
                    "Floor is outside elevator limits"
            );
        }

        if (startFloor == destFloor) {
            throw new IllegalArgumentException(
                    "Start and destination floors must be different"
            );
        }

        synchronized (selectedElevator) {

            // Αποφεύγουμε την καταχώριση ίδιου αιτήματος δύο φορές.
            for (Stop stop : selectedElevator.getStops()) {
                if (stop.getPickUp().contains(requestId)
                        || stop.getDropOff().contains(requestId)) {

                    throw new IllegalArgumentException(
                            "Request already exists: " + requestId
                    );
                }
            }

            // Δημιουργούμε τη στάση επιβίβασης.
            Stop pickupStop = new Stop(startFloor);
            pickupStop.addPickUp(requestId);

            // Δημιουργούμε τη στάση αποβίβασης.
            Stop destinationStop = new Stop(destFloor);
            destinationStop.addDropOff(requestId);

            // Προσθέτουμε και τις δύο στάσεις στον ανελκυστήρα.
            selectedElevator.addStop(pickupStop);
            selectedElevator.addStop(destinationStop);
        }

        // Αν κινείται ήδη, το Path δεν ξεκινά δεύτερο worker.
        // Αν είναι ανενεργός, ξεκινά την εξυπηρέτηση.
        Path.executeRoute(selectedElevator, startFloor, destFloor);

        System.out.println(
                "Request " + requestId
                        + " assigned to elevator "
                        + selectedElevator.getElevatorName()
        );
    }

    // Εμφανίζει την τρέχουσα κατάσταση του ανελκυστήρα.
    public static void showStatus(Elevator elevator) {

        System.out.println("------------------------------");
        System.out.println(
                "Elevator: " + elevator.getElevatorName()
        );
        System.out.println(
                "Current floor: " + elevator.getCurrentFloor()
        );
        System.out.println(
                "Direction: " + elevator.getDirection()
        );
        System.out.println(
                "Status: " + elevator.getStatus()
        );
        System.out.println(
                "Doors: " + elevator.getDoors()
        );
        System.out.println(
                "Passengers: " + elevator.getOnboard().size()
                        + "/" + elevator.getCapacity()
        );
        System.out.println(
                "Upcoming stops: " + elevator.getStops().size()
        );
        System.out.println("------------------------------");
    }
}
