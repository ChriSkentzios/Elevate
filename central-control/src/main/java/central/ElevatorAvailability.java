package central;

public class ElevatorAvailability {

    private static final int ELEVATOR_COUNT = 2;
    private static final int CAPACITY = 12;

    private static final int[] people = new int[ELEVATOR_COUNT]; // δημιουργία πίνακα ατόμων ανά ασανσέρ
    private static final boolean[] available = new boolean[ELEVATOR_COUNT]; // δημιουργία λογικού πίνακα χωρητικότητας

    static {
        resetAllInternal();
    }

    private static void resetAllInternal() {
        for (int i = 0; i < ELEVATOR_COUNT; i++) {
            people[i] = 0;
            available[i] = true;
        }
    }

    private static void validateElevator(int elevator) {
        if (elevator < 0 || elevator >= ELEVATOR_COUNT) {
            throw new IllegalArgumentException("Invalid elevator index");
        }
    }

    public static synchronized void reset() {
        resetAllInternal();
    }

    public static synchronized void resetElevator(int elevator) {
        validateElevator(elevator);
        people[elevator] = 0;
        available[elevator] = true;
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

    // Ενημερώνει τον αριθμό ατόμων στον ανελκυστήρα μετά από είσοδο/έξοδο
    public static synchronized void updatePeople(int elevator, int count) {
        validateElevator(elevator);
        if (count < 0 || count > CAPACITY) {
            throw new IllegalArgumentException("Invalid passenger count");
        }

        people[elevator] = count;
        available[elevator] = count < CAPACITY;
    }
    
}

