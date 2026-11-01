public class ElevatorRoute {
    
    public static Elevator A = new Elevator(1);
    public static Elevator B = new Elevator(2);
    public static void main(String[] args) {
        
        int elevateId = ElevatorAlgorithm.getElevator();
        int route = ElevatorAlgorithm.getRoute();
        int destination = ElevatorAlgorithm.getDestination();

        Path.executeRoute(elevateId, route, destination);
        
        showStatus(A);
        showStatus(B);
    }

    public static void showStatus(Elevator elevator) {
        System.out.println("Elevator: " + elevator.getElevatorId());
        System.out.println("Current floor: " + elevator.getCurrentFloor());
        System.out.println("Direction: " + elevator.getDirection());
        System.out.println("Status: " + elevator.getStatus());
    }
}