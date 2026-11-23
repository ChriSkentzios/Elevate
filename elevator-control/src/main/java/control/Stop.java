import java.util.ArrayList;
import java.util.List;

/**
 * Αναπαριστά μια στάση του ανελκυστήρα
 * και διαχειρίζεται τα αιτήματα επιβίβασης
 * και αποβίβασης σε έναν συγκεκριμένο όροφο.
 */
public class Stop {

    // Ο όροφος της στάσης.
    private final int floor;

    // Τα αιτήματα επιβίβασης.
    private final List<String> pickUp;

    // Τα αιτήματα αποβίβασης.
    private final List<String> dropOff;


    /**
     * Δημιουργεί μια νέα στάση σε συγκεκριμένο όροφο.
     */
    public Stop(int floor) {

        this.floor = floor;

        this.pickUp = new ArrayList<>();
        this.dropOff = new ArrayList<>();
    }


    // -------------------- GETTERS --------------------

    // Επιστρέφει τον όροφο της στάσης.
    public int getFloor() {
        return floor;
    }

    // Επιστρέφει αντίγραφο των αιτημάτων επιβίβασης.
    public List<String> getPickUp() {
        return new ArrayList<>(pickUp);
    }

    // Επιστρέφει αντίγραφο των αιτημάτων αποβίβασης.
    public List<String> getDropOff() {
        return new ArrayList<>(dropOff);
    }


    // -------------------- PICK UP --------------------

    // Προσθέτει αίτημα επιβίβασης.
    public void addPickUp(String requestId) {

        validateRequestId(requestId);

        if (pickUp.contains(requestId)) {
            throw new IllegalArgumentException(
                    "Pickup request already exists");
        }

        pickUp.add(requestId);
    }

    // Αφαιρεί αίτημα επιβίβασης.
    public void removePickUp(String requestId) {
        pickUp.remove(requestId);
    }


    // -------------------- DROP OFF --------------------

    // Προσθέτει αίτημα αποβίβασης.
    public void addDropOff(String requestId) {

        validateRequestId(requestId);

        if (dropOff.contains(requestId)) {
            throw new IllegalArgumentException(
                    "Drop-off request already exists");
        }

        dropOff.add(requestId);
    }

    // Αφαιρεί αίτημα αποβίβασης.
    public void removeDropOff(String requestId) {
        dropOff.remove(requestId);
    }


    // -------------------- VALIDATION --------------------

    // Ελέγχει αν το αναγνωριστικό ενός αιτήματος είναι έγκυρο.
    private void validateRequestId(String requestId) {

        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException(
                    "Invalid request ID");
        }
    }
}
