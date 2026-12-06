package control;

// Ένα γεγονός του ανελκυστήρα, όπως το ορίζει η σύμβαση REST (ενότητα 6).
// Ο χρόνος timeMs μετριέται τη στιγμή που έγινε το γεγονός, όχι όταν
// στέλνεται, ώστε η αξιολόγηση να μετρά σωστούς χρόνους.
public record ElevatorEvent(
        String elevator,
        Type event,
        String requestId,
        int floor,
        long timeMs) {

    public enum Type {
        // Ο επιβάτης μπήκε στον ανελκυστήρα.
        PICKED_UP,
        // Ο επιβάτης βγήκε στον προορισμό του.
        DROPPED_OFF,
        // Ο ανελκυστήρας τελείωσε όλες τις στάσεις του (requestId null).
        IDLE
    }
}
