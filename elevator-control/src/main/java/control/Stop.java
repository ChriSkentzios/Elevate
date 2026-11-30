package control;

import java.util.ArrayList;
import java.util.List;

/**
 * Αναπαριστά μια στάση του ανελκυστήρα
 * και διαχειρίζεται τα αιτήματα επιβίβασης
 * και αποβίβασης σε έναν συγκεκριμένο όροφο.
 */
public class Stop {

    private final int floor;
    private final List<String> pickUp;
    private final List<String> dropOff;

    public Stop(int floor) {
        this.floor = floor;
        this.pickUp = new ArrayList<>();
        this.dropOff = new ArrayList<>();
    }

    // GETTERS

    public int getFloor() {
        return floor;
    }

    public List<String> getPickUp() {
        return new ArrayList<>(pickUp);
    }

    public List<String> getDropOff() {
        return new ArrayList<>(dropOff);
    }

    // PICK UP

    public void addPickUp(String requestId) {
        validateRequestId(requestId);

        if (pickUp.contains(requestId) || dropOff.contains(requestId)) {
            throw new IllegalArgumentException(
                    "Request already exists at this stop");
        }

        pickUp.add(requestId);
    }

    public void removePickUp(String requestId) {
        validateRequestId(requestId);
        pickUp.remove(requestId);
    }

    // DROP OFF

    public void addDropOff(String requestId) {
        validateRequestId(requestId);

        if (dropOff.contains(requestId) || pickUp.contains(requestId)) {
            throw new IllegalArgumentException(
                    "Request already exists at this stop");
        }

        dropOff.add(requestId);
    }

    public void removeDropOff(String requestId) {
        validateRequestId(requestId);
        dropOff.remove(requestId);
    }

    // VALIDATION

    private void validateRequestId(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException(
                    "Invalid request ID");
        }
    }
}
