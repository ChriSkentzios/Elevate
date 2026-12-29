
package central;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorAvailabilityTest {

    private static final int CAPACITY = 12;

    @BeforeEach
    void setUp() {
        // Επαναφορά των δύο ανελκυστήρων στην αρχική κατάσταση
        ElevatorAvailability.updatePeople(0, 0);
        ElevatorAvailability.updatePeople(1, 0);
    }

    // 1. Αρχική διαθεσιμότητα ανελκυστήρων
    @Test
    void elevatorsAreAvailableInitially() {

        assertTrue(ElevatorAvailability.getAvailability(0));
        assertTrue(ElevatorAvailability.getAvailability(1));

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertEquals(0, ElevatorAvailability.getPeople(1));
    }

    // 2. Είσοδος επιβάτη
    @Test
    void newEntranceIncreasesPassengerCount() {

        ElevatorAvailability.newEntrance(0);

        assertEquals(1, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    // 3. Πολλαπλές είσοδοι επιβατών
    @Test
    void multipleEntrancesIncreasePassengerCount() {

        for (int i = 0; i < 5; i++) {
            ElevatorAvailability.newEntrance(0);
        }

        assertEquals(5, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    // 4. Έξοδος επιβάτη
    @Test
    void exitElevatorDecreasesPassengerCount() {

        ElevatorAvailability.updatePeople(0, 5);

        ElevatorAvailability.exitElevator(0);

        assertEquals(4, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    // 5. Έλεγχος μέγιστης χωρητικότητας
    @Test
    void elevatorBecomesUnavailableWhenFull() {

        ElevatorAvailability.updatePeople(0, CAPACITY);

        assertEquals(CAPACITY, ElevatorAvailability.getPeople(0));
        assertFalse(ElevatorAvailability.getAvailability(0));
    }

    // 6. Δεν επιτρέπεται είσοδος όταν ο ανελκυστήρας είναι γεμάτος
    @Test
    void cannotEnterWhenElevatorIsFull() {

        ElevatorAvailability.updatePeople(0, CAPACITY);

        assertThrows(
                IllegalStateException.class,
                () -> ElevatorAvailability.newEntrance(0)
        );

        assertEquals(CAPACITY, ElevatorAvailability.getPeople(0));
        assertFalse(ElevatorAvailability.getAvailability(0));
    }

    // 7. Διαθεσιμότητα μετά την έξοδο από γεμάτο ανελκυστήρα
    @Test
    void elevatorBecomesAvailableAfterPassengerExits() {

        ElevatorAvailability.updatePeople(0, CAPACITY);

        ElevatorAvailability.exitElevator(0);

        assertEquals(11, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    // 8. Δεν επιτρέπεται αρνητικός αριθμός επιβατών
    @Test
    void passengerCountCannotBeNegative() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.updatePeople(0, -1)
        );
    }

    // 9. Δεν επιτρέπεται αριθμός επιβατών μεγαλύτερος από τη χωρητικότητα
    @Test
    void passengerCountCannotExceedCapacity() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.updatePeople(0, 13)
        );
    }

    // 10. Έξοδος από άδειο ανελκυστήρα
    @Test
    void exitFromEmptyElevatorDoesNotDecreaseBelowZero() {

        ElevatorAvailability.exitElevator(0);

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    // 11. Ενημέρωση αριθμού επιβατών
    @Test
    void updatePeopleChangesPassengerCount() {

        ElevatorAvailability.updatePeople(0, 7);

        assertEquals(7, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    // 12. Ενημέρωση σε πλήρη χωρητικότητα
    @Test
    void updatePeopleToCapacityMakesElevatorUnavailable() {

        ElevatorAvailability.updatePeople(1, CAPACITY);

        assertEquals(CAPACITY, ElevatorAvailability.getPeople(1));
        assertFalse(ElevatorAvailability.getAvailability(1));
    }

    // 13. Οι ανελκυστήρες έχουν ανεξάρτητη χωρητικότητα
    @Test
    void elevatorsMaintainIndependentPassengerCounts() {

        ElevatorAvailability.updatePeople(0, 5);
        ElevatorAvailability.updatePeople(1, 8);

        assertEquals(5, ElevatorAvailability.getPeople(0));
        assertEquals(8, ElevatorAvailability.getPeople(1));
    }

    // 14. Η έξοδος από έναν ανελκυστήρα δεν επηρεάζει τον άλλο
    @Test
    void exitFromOneElevatorDoesNotAffectTheOther() {

        ElevatorAvailability.updatePeople(0, 5);
        ElevatorAvailability.updatePeople(1, 8);

        ElevatorAvailability.exitElevator(0);

        assertEquals(4, ElevatorAvailability.getPeople(0));
        assertEquals(8, ElevatorAvailability.getPeople(1));
    }

    // 15. Έλεγχος μη έγκυρου δείκτη ανελκυστήρα
    @Test
    void rejectsInvalidElevatorIndex() {

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.getAvailability(2)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.getPeople(-1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.newEntrance(2)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.exitElevator(-1)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ElevatorAvailability.updatePeople(2, 5)
        );
    }

    // 16. Επιστροφή σε διαθεσιμότητα μετά από ενημέρωση
    @Test
    void updatePeopleRestoresAvailability() {

        ElevatorAvailability.updatePeople(0, CAPACITY);

        assertFalse(ElevatorAvailability.getAvailability(0));

        ElevatorAvailability.updatePeople(0, 6);

        assertTrue(ElevatorAvailability.getAvailability(0));
        assertEquals(6, ElevatorAvailability.getPeople(0));
    }
}
