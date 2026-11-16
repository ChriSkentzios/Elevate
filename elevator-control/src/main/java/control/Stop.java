import java.util.ArrayList;
import java.util.List;

public class Stop {

    // Ο όροφος στον οποίο βρίσκεται η συγκεκριμένη στάση
    private final int floor;

    // Λίστα με τα αιτήματα των επιβατών που θα επιβιβαστούν
    private final List<String> pickUp;

    // Λίστα με τα αιτήματα των επιβατών που θα αποβιβαστούν
    private final List<String> dropOff;

    // Constructor: δημιουργεί μια νέα στάση σε συγκεκριμένο όροφο
    public Stop(int floor) {
        this.floor = floor;
        this.pickUp = new ArrayList<>();
        this.dropOff = new ArrayList<>();
    }

    // Επιστρέφει τον όροφο της στάσης
    public int getFloor() {
        return floor;
    }

    // Επιστρέφει τη λίστα των επιβατών για επιβίβαση
    public List<String> getPickUp() {
        return new ArrayList<>(pickUp);
    }

    // Επιστρέφει τη λίστα των επιβατών για αποβίβαση
    public List<String> getDropOff() {
        return new ArrayList<>(dropOff);
    }

    // Προσθέτει ένα αίτημα επιβίβασης στη στάση
    public void addPickUp(String requestId) {
        pickUp.add(requestId);
    }

    // Προσθέτει ένα αίτημα αποβίβασης στη στάση
    public void addDropOff(String requestId) {
        dropOff.add(requestId);
    }

    // Αφαιρεί ένα αίτημα επιβίβασης όταν εξυπηρετηθεί
    public void removePickUp(String requestId) {
        pickUp.remove(requestId);
    }

    // Αφαιρεί ένα αίτημα αποβίβασης όταν εξυπηρετηθεί
    public void removeDropOff(String requestId) {
        dropOff.remove(requestId);
    }
}