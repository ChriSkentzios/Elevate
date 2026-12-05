package rest;

import java.io.IOException;

// Η κλήση HTTP που στέλνει ένα γεγονός, πίσω από ένα μικρό interface ώστε
// τα tests να δίνουν ψεύτικες απαντήσεις χωρίς δίκτυο.
@FunctionalInterface
public interface EventTransport {

    // Στέλνει το JSON με POST και επιστρέφει τον κωδικό HTTP της απάντησης.
    // IOException αν δεν υπάρξει απάντηση (κλειστό, timeout, κ.λπ.).
    int post(String url, String json)
            throws IOException, InterruptedException;
}
