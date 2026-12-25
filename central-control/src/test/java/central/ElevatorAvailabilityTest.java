package central;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorAvailabilityTest {

    @BeforeEach
    void reset() {
        ElevatorAvailability.reset();
    }

    @Test
    void initialAvailabilityShouldBeTrue() {
        assertTrue(ElevatorAvailability.getAvailability(0));
        assertTrue(ElevatorAvailability.getAvailability(1));
    }

    @Test
    void newEntranceShouldIncreasePeople() {
        ElevatorAvailability.newEntrance(0);

        assertEquals(1, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void exitElevatorShouldDecreasePeople() {
        ElevatorAvailability.updatePeople(0, 5);

        ElevatorAvailability.exitElevator(0);

        assertEquals(4, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void elevatorShouldBecomeUnavailableAtCapacity() {
        ElevatorAvailability.updatePeople(0, 12);

        assertFalse(ElevatorAvailability.getAvailability(0));
    }

    @Test
    void elevatorShouldBecomeAvailableAfterExit() {
        ElevatorAvailability.updatePeople(0, 12);

        ElevatorAvailability.exitElevator(0);

        assertTrue(ElevatorAvailability.getAvailability(0));
        assertEquals(11, ElevatorAvailability.getPeople(0));
    }

    @Test
    void shouldThrowExceptionWhenElevatorIsFull() {
        ElevatorAvailability.updatePeople(0, 12);

        assertThrows(IllegalStateException.class,
                () -> ElevatorAvailability.newEntrance(0));
    }

    @Test
    void shouldThrowExceptionForInvalidPassengerCount() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorAvailability.updatePeople(0, 13));

        assertThrows(IllegalArgumentException.class,
                () -> ElevatorAvailability.updatePeople(0, -1));
    }

    @Test
    void shouldThrowExceptionForInvalidElevator() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorAvailability.getPeople(2));

        assertThrows(IllegalArgumentException.class,
                () -> ElevatorAvailability.getAvailability(-1));
    }

    @Test
    void shouldNotDecreaseBelowZero() {
        ElevatorAvailability.exitElevator(0);

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertTrue(ElevatorAvailability.getAvailability(0));
    }
}
