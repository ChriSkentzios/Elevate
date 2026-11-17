
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ElevatorAvailabilityTest {

    // Εκτελείται πριν από ΚΑΘΕ test.
    @BeforeEach
    void setUp() {
        ElevatorAvailability.updatePeople(0, 0);
        ElevatorAvailability.updatePeople(1, 0);
    }

    @Test
    void initialAvailabilityShouldBeTrue() {

        assertTrue(ElevatorAvailability.getAvailability(0));
        assertTrue(ElevatorAvailability.getAvailability(1));
    }

    @Test
    void initialPeopleShouldBeZero() {

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertEquals(0, ElevatorAvailability.getPeople(1));
    }

    @Test
    void newEntranceShouldIncreasePeople() {

        ElevatorAvailability.newEntrance(0);

        assertEquals(1, ElevatorAvailability.getPeople(0));
    }

    @Test
    void newEntranceShouldKeepElevatorAvailable() {

        ElevatorAvailability.newEntrance(0);

        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void elevatorShouldBecomeUnavailableAtCapacity() {

        ElevatorAvailability.updatePeople(0, 11);

        ElevatorAvailability.newEntrance(0);

        assertEquals(12, ElevatorAvailability.getPeople(0));
        assertFalse(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void newEntranceShouldThrowExceptionWhenFull() {

        ElevatorAvailability.updatePeople(0, 12);

        assertThrows(IllegalStateException.class, () -> {
            ElevatorAvailability.newEntrance(0);
        });
    }

    @Test
    void exitElevatorShouldDecreasePeople() {

        ElevatorAvailability.updatePeople(0, 5);

        ElevatorAvailability.exitElevator(0);

        assertEquals(4, ElevatorAvailability.getPeople(0));
    }

    @Test
    void exitElevatorShouldNotMakePeopleNegative() {

        ElevatorAvailability.exitElevator(0);

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void updatePeopleShouldUpdateCorrectly() {

        ElevatorAvailability.updatePeople(0, 8);

        assertEquals(8, ElevatorAvailability.getPeople(0));
    }

    @Test
    void updatePeopleShouldUpdateAvailability() {

        ElevatorAvailability.updatePeople(0, 12);

        assertFalse(ElevatorAvailability.getAvailability(0));

        ElevatorAvailability.updatePeople(0, 10);

        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void updatePeopleShouldRejectNegativeCount() {

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.updatePeople(0, -1);
        });
    }

    private void assertThrows(Class<IllegalArgumentException> class1, Object object) {
        // TODO Auto-generated method stub
        throw new UnsupportedOperationException("Unimplemented method 'assertThrows'");
    }

    @Test
    void updatePeopleShouldRejectCountAboveCapacity() {

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.updatePeople(0, 13);
        });
    }

    @Test
    void invalidElevatorIndexShouldThrowException() {

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.getAvailability(-1);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.getPeople(2);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.newEntrance(2);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.exitElevator(-1);
        });

        assertThrows(IllegalArgumentException.class, () -> {
            ElevatorAvailability.updatePeople(2, 5);
        });
    }

    @Test
    void elevatorsShouldMaintainIndependentPassengerCounts() {

        ElevatorAvailability.updatePeople(0, 5);
        ElevatorAvailability.updatePeople(1, 8);

        assertEquals(5, ElevatorAvailability.getPeople(0));
        assertEquals(8, ElevatorAvailability.getPeople(1));
    }
}
