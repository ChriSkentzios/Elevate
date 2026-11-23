public class ElevatorRoute {

    // Δημιουργία δύο ανεξάρτητων ανελκυστήρων.
    public static Elevator A = new Elevator("A", 0, 2, 12);
    public static Elevator B = new Elevator("B", 0, 2, 12);

    public static void main(String[] args) {

        System.out.println("Elevator control system started.");

        showStatus(A);
        showStatus(B);
    }

    // Εμφάνιση της κατάστασης ενός ανελκυστήρα.
    public static void showStatus(Elevator elevator) {

        System.out.println("\nElevator: " + elevator.getElevatorName());
        System.out.println("ID: " + elevator.getElevatorId());
        System.out.println("Current floor: " + elevator.getCurrentFloor());
        System.out.println("Direction: " + elevator.getDirection());
        System.out.println("Status: " + elevator.getStatus());
        System.out.println("Doors: " + elevator.getDoors());
        System.out.println("Passengers: "
                + elevator.getLoad() + "/" + elevator.getCapacity());
        System.out.println("Upcoming stops: "
                + elevator.getStops().size());
    }
}
