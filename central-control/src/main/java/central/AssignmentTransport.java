package central;

import java.io.IOException;

// Η κλήση HTTP προς έναν ανελκυστήρα, πίσω από ένα μικρό interface ώστε τα
// tests να δίνουν ψεύτικες απαντήσεις χωρίς δίκτυο.
@FunctionalInterface
interface AssignmentTransport {

    // Στέλνει το JSON με POST και επιστρέφει τον κωδικό HTTP της απάντησης.
    // IOException αν δεν υπάρξει απάντηση (κλειστό, timeout, κ.λπ.).
    int post(String url, String json) throws IOException, InterruptedException;
}
