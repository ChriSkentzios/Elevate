public class ElevatorAlgorithm {

    private static final int ELEVATOR_COUNT = 2;
    private static final int FLOOR_COUNT = 3;
    private static final double TIME_PER_FLOOR = 1.8715;

    // Τρέχων όροφος κάθε ανελκυστήρα.
    private static final int[] currentFloor = new int[ELEVATOR_COUNT];

    public ElevatorAlgorithm() {
    }

    // Καλείται όταν το σύστημα ελέγχου αναφέρει νέα θέση.
    public static synchronized void updateElevatorFloor(
            int elevator, int floor) {

        validateElevator(elevator);
        validateFloor(floor);

        currentFloor[elevator] = floor;
    }

    // Επιλογή και δέσμευση του ανελκυστήρα με τον μικρότερο χρόνο.
    // Επιστρέφει 0 ή 1 αν γίνει ανάθεση, αλλιώς -1.
    public int chooseElevator(int userFloor, int destinationFloor) {

        validateFloor(userFloor);
        validateFloor(destinationFloor);

        if (userFloor == destinationFloor) {
            throw new IllegalArgumentException(
                    "Start floor and destination floor must differ");
        }

        // Κοινός συγχρονισμός για τη θέση και τη δέσμευση.
        synchronized (ElevatorAlgorithm.class) {
            synchronized (ElevatorAvailability.class) {

                int selectedElevator = -1;
                double minimumTime = Double.MAX_VALUE;

                for (int i = 0; i < ELEVATOR_COUNT; i++) {

                    if (!ElevatorAvailability.getAvailability(i)) {
                        continue;
                    }

                    double arrivalTime =
                            Math.abs(currentFloor[i] - userFloor)
                                    * TIME_PER_FLOOR;

                    if (arrivalTime < minimumTime) {
                        minimumTime = arrivalTime;
                        selectedElevator = i;
                    }
                }

                // Δεν υπάρχει διαθέσιμο ασανσέρ.
                if (selectedElevator == -1) {
                    return -1;
                }

                // Δέσμευση μόνο στο ασανσέρ που επιλέχθηκε.
                ElevatorAvailability.newEntrance(selectedElevator);

                return selectedElevator;
            }
        }
    }

    public static synchronized int getCurrentFloor(int elevator) {
        validateElevator(elevator);
        return currentFloor[elevator];
    }

    public static synchronized double calculateArrivalTime(
            int elevator, int userFloor) {

        validateElevator(elevator);
        validateFloor(userFloor);

        return Math.abs(currentFloor[elevator] - userFloor)
                * TIME_PER_FLOOR;
    }

    private static void validateElevator(int elevator) {
        if (elevator < 0 || elevator >= ELEVATOR_COUNT) {
            throw new IllegalArgumentException("Invalid elevator index");
        }
    }

    private static void validateFloor(int floor) {
        if (floor < 0 || floor >= FLOOR_COUNT) {
            throw new IllegalArgumentException("Invalid floor");
        }
    }
}
