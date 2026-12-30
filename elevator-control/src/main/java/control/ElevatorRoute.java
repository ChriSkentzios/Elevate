package control;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class ElevatorRoute {

    // Όρια του μαθήματος: 2 έως 20 ανελκυστήρες.
    public static final int MIN_ELEVATOR_COUNT = 2;
    public static final int MAX_ELEVATOR_COUNT = 20;

    // Προεπιλογή, ίδια με πριν: A και B, όροφοι 0-2, χωρητικότητα 12.
    public static final int DEFAULT_ELEVATOR_COUNT = 2;
    public static final int DEFAULT_MIN_FLOOR = 0;
    public static final int DEFAULT_MAX_FLOOR = 2;
    public static final int DEFAULT_CAPACITY = 12;

    // Οι ανελκυστήρες, με κλειδί το γράμμα τους (A, B, C, ...).
    private static final Map<String, Elevator> elevators = new LinkedHashMap<>();

    static {
        configure(DEFAULT_ELEVATOR_COUNT, DEFAULT_MIN_FLOOR,
                DEFAULT_MAX_FLOOR, DEFAULT_CAPACITY);
    }

    public static void main(String[] args) {
        System.out.println("Elevator control system started.");

        for (Elevator elevator : getElevators()) {
            showStatus(elevator);
        }
    }

    // Φτιάχνει τους ανελκυστήρες A, B, C, ... με τις τιμές που δίνονται.
    // Αντικαθιστά όσους υπήρχαν· αν μια τιμή είναι άκυρη, δεν αλλάζει τίποτα.
    public static synchronized void configure(
            int elevatorCount,
            int minFloor,
            int maxFloor,
            int capacity) {

        if (elevatorCount < MIN_ELEVATOR_COUNT
                || elevatorCount > MAX_ELEVATOR_COUNT) {
            throw new IllegalArgumentException(
                    "Elevator count must be between "
                            + MIN_ELEVATOR_COUNT + " and "
                            + MAX_ELEVATOR_COUNT
            );
        }

        Map<String, Elevator> created = new LinkedHashMap<>();

        for (int i = 0; i < elevatorCount; i++) {
            String name = String.valueOf((char) ('A' + i));
            created.put(name,
                    new Elevator(name, minFloor, maxFloor, capacity));
        }

        elevators.clear();
        elevators.putAll(created);
    }

    // Φτιάχνει μόνο τον ανελκυστήρα με αυτό το γράμμα, για ένα πρόγραμμα
    // ανά ανελκυστήρα. Αντικαθιστά όσους υπήρχαν· αν μια τιμή είναι άκυρη,
    // δεν αλλάζει τίποτα.
    public static synchronized Elevator configureSingle(
            String elevatorName,
            int minFloor,
            int maxFloor,
            int capacity) {

        Elevator created =
                new Elevator(elevatorName, minFloor, maxFloor, capacity);

        elevators.clear();
        elevators.put(elevatorName, created);

        return created;
    }

    // Επιστρέφει τον ανελκυστήρα με αυτό το γράμμα (πεζά ή κεφαλαία).
    public static synchronized Elevator getElevator(String elevatorName) {
        Elevator elevator = (elevatorName == null)
                ? null
                : elevators.get(elevatorName.toUpperCase(Locale.ROOT));

        if (elevator == null) {
            throw new IllegalArgumentException(
                    "Unknown elevator: " + elevatorName
            );
        }

        return elevator;
    }

    // Επιστρέφει όλους τους ανελκυστήρες, με τη σειρά των γραμμάτων.
    public static synchronized List<Elevator> getElevators() {
        return List.copyOf(elevators.values());
    }

    // Καταχωρίζει ένα νέο αίτημα στον επιλεγμένο ανελκυστήρα.
    public static void assignRoute(
            String elevatorName,
            int startFloor,
            int destFloor,
            String requestId) {

        Elevator selectedElevator = getElevator(elevatorName);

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

            // Αποφεύγουμε την καταχώριση ίδιου αιτήματος δύο φορές. Αν
            // ξανάρθει το ίδιο αίτημα με τους ίδιους ορόφους (επανάληψη
            // του κεντρικού επειδή άργησε η απάντηση), το δεχόμαστε χωρίς
            // να αλλάξει τίποτα· με άλλους ορόφους είναι λάθος. Για
            // επιβάτη που έχει ήδη μπει, ελέγχεται μόνο ο προορισμός.
            boolean known =
                    selectedElevator.getOnboard().contains(requestId);
            boolean sameFloors = true;

            for (Stop stop : selectedElevator.getStops()) {
                if (stop.getPickUp().contains(requestId)) {
                    known = true;
                    sameFloors &= stop.getFloor() == startFloor;
                }

                if (stop.getDropOff().contains(requestId)) {
                    known = true;
                    sameFloors &= stop.getFloor() == destFloor;
                }
            }

            if (known) {
                if (!sameFloors) {
                    throw new IllegalArgumentException(
                            "Request already exists: " + requestId
                    );
                }

                System.out.println(
                        "Request " + requestId
                                + " was already assigned to elevator "
                                + selectedElevator.getElevatorName()
                );
                return;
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
            System.out.println(selectedElevator.getStatusLine());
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
