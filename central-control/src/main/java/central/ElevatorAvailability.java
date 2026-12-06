package central;

public class ElevatorAvailability {

    private static final int CAPACITY = 12;

    private static int[] people; //πίνακας ατόμων ανά ασανσέρ

    private static boolean[] available; //λογικός πίνακας χωρητικότητας

    static {// αρχικοποίηση πινάκων, με την προεπιλογή των 2 ανελκυστήρων
        configure(ElevatorAlgorithm.DEFAULT_ELEVATOR_COUNT);
    }

    // Ορίζει πόσοι είναι οι ανελκυστήρες: όλοι άδειοι και διαθέσιμοι.
    public static synchronized void configure(int elevatorCount) {
        if (elevatorCount < ElevatorAlgorithm.MIN_ELEVATORS
                || elevatorCount > ElevatorAlgorithm.MAX_ELEVATORS) {
            throw new IllegalArgumentException("Invalid elevator count");
        }

        people = new int[elevatorCount];
        available = new boolean[elevatorCount];

        for (int i = 0; i < elevatorCount; i++) {
            people[i] = 0;
            available[i] = true;
        }
    }

    private static void validateElevator(int elevator) {
        if (elevator < 0 || elevator >= people.length) {
        throw new IllegalArgumentException("Invalid elevator index");
        }
    }

    // Πόσοι επιβάτες χωρούν σε κάθε ανελκυστήρα.
    public static int getCapacity() {
        return CAPACITY;
    }

    public static synchronized boolean getAvailability(int elevator) {
        validateElevator(elevator);
        return available[elevator];
    }

    public static synchronized int getPeople(int elevator) {
        validateElevator(elevator);
        return people[elevator];
    }

    // Καταχώριση νέου επιβάτη.
    public static synchronized void newEntrance(int elevator) {
        validateElevator(elevator);
        if (people[elevator] >= CAPACITY) {
            throw new IllegalStateException("Elevator is full");
        }

        people[elevator]++;
        available[elevator] = people[elevator] < CAPACITY;
    }

    // Καταχώριση εξόδου επιβάτη.
    public static synchronized void exitElevator(int elevator) {
        validateElevator(elevator);
        if (people[elevator] > 0) {
            people[elevator]--;
        }

        available[elevator] = people[elevator] < CAPACITY;
    }

    public static synchronized void updatePeople(int elevator, int count) { // ανενεωνει τον αριθμο ατόμων στον ανελκυστήρα μετά από είσοδο/έξοδο
        validateElevator(elevator);
        if (count < 0 || count > CAPACITY) {
        throw new IllegalArgumentException("Invalid passenger count");
        }

        people[elevator] = count;
        available[elevator] = count < CAPACITY;
    }
    
}
