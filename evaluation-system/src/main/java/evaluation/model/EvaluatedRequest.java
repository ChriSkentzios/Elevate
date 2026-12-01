package evaluation.model;

public class EvaluatedRequest {

    private final String id;
    private final double createdAt;
    private Double assignedAt;
    private Double pickedUpAt;
    private Double completedAt;

    public EvaluatedRequest(String id, double createdAt, Double assignedAt, Double pickedUpAt, Double completedAt) {
        // Βασικός έλεγχος εγκυρότητας για να μην περάσουν λάθος δεδομένα στους υπολογισμούς
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("Invalid request id");
        }
        if (createdAt < 0) {
            throw new IllegalArgumentException("Negative created time");
        }

        this.id = id;
        this.createdAt = createdAt;
        this.assignedAt = assignedAt;
        this.pickedUpAt = pickedUpAt;
        this.completedAt = completedAt;
    }

    public String getId() {
        return id;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    // Επιστρέφει null αν ο επιβάτης δεν επιβιβάστηκε ποτέ
    public Double waitingTime() {
        if (pickedUpAt == null) {
            return null;
        }
        return pickedUpAt - createdAt;
    }

    // Χρόνος παραμονής μέσα στον ανελκυστήρα (null αν δεν ολοκληρώθηκε η διαδρομή)
    public Double travelTime() {
        if (pickedUpAt == null || completedAt == null) {
            return null;
        }
        return completedAt - pickedUpAt;
    }
}

