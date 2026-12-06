package control;

// Ό,τι θέλει να μαθαίνει τα γεγονότα του ανελκυστήρα. Το Path το καλεί από
// το νήμα κίνησης, οπότε πρέπει να επιστρέφει αμέσως.
@FunctionalInterface
public interface ElevatorEventListener {

    // Δεν κάνει τίποτα· η προεπιλογή του Path.
    ElevatorEventListener NONE = event -> { };

    void onEvent(ElevatorEvent event);
}
