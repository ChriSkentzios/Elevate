package central;

import java.util.List;

// Πού πηγαίνουν οι αναθέσεις του κεντρικού. Το RequestService μιλά μόνο
// με αυτό το interface, ώστε τα tests να καταγράφουν τις αναθέσεις χωρίς
// δίκτυο.
interface Dispatcher {

    // Δεν στέλνει τίποτα· για όσα tests δεν ασχολούνται με την αποστολή.
    Dispatcher NONE = new Dispatcher() {
        @Override
        public void dispatch(Assignment assignment) {
        }

        @Override
        public void clear() {
        }

        @Override
        public List<String> resetElevators() {
            return List.of();
        }
    };

    // Μία ανάθεση προς έναν ανελκυστήρα, όπως τη ζητά η σύμβαση REST
    // (ενότητα 4).
    record Assignment(String elevator, int requestId,
                      int originFloor, int destinationFloor) {
    }

    // Βάζει την ανάθεση στην ουρά του ανελκυστήρα της και επιστρέφει αμέσως.
    void dispatch(Assignment assignment);

    // Πετά όσες αναθέσεις δεν έχουν σταλεί ακόμα (POST /reset).
    void clear();

    // Στέλνει POST /reset σε κάθε ανελκυστήρα, ώστε να ξεχάσουν τα παλιά
    // αιτήματα. Επιστρέφει τα γράμματα όσων δεν το δέχτηκαν.
    List<String> resetElevators();
}
