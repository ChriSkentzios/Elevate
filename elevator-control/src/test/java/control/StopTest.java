package control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StopTest {

    @Test
    void testStopInitialization() {
        Stop stop = new Stop(2);

        assertEquals(2, stop.getFloor());
        assertTrue(stop.getPickUp().isEmpty());
        assertTrue(stop.getDropOff().isEmpty());
    }

    @Test
    void testAddPickUp() {
        Stop stop = new Stop(1);

        stop.addPickUp("R1");

        assertTrue(stop.getPickUp().contains("R1"));
        assertEquals(1, stop.getPickUp().size());
    }

    @Test
    void testAddDropOff() {
        Stop stop = new Stop(2);

        stop.addDropOff("R1");

        assertTrue(stop.getDropOff().contains("R1"));
        assertEquals(1, stop.getDropOff().size());
    }

    @Test
    void testDuplicatePickUp() {
        Stop stop = new Stop(1);

        stop.addPickUp("R1");

        assertThrows(IllegalArgumentException.class,
                () -> stop.addPickUp("R1"));
    }

    @Test
    void testDuplicateDropOff() {
        Stop stop = new Stop(1);

        stop.addDropOff("R1");

        assertThrows(IllegalArgumentException.class,
                () -> stop.addDropOff("R1"));
    }

    @Test
    void testSameRequestCannotBePickUpAndDropOff() {
        Stop stop = new Stop(1);

        stop.addPickUp("R1");

        assertThrows(IllegalArgumentException.class,
                () -> stop.addDropOff("R1"));
    }

    @Test
    void testSameRequestCannotBeDropOffAndPickUp() {
        Stop stop = new Stop(1);

        stop.addDropOff("R1");

        assertThrows(IllegalArgumentException.class,
                () -> stop.addPickUp("R1"));
    }

    @Test
    void testInvalidRequestIds() {
        Stop stop = new Stop(1);

        assertThrows(IllegalArgumentException.class,
                () -> stop.addPickUp(null));

        assertThrows(IllegalArgumentException.class,
                () -> stop.addPickUp(" "));

        assertThrows(IllegalArgumentException.class,
                () -> stop.addDropOff(null));

        assertThrows(IllegalArgumentException.class,
                () -> stop.addDropOff(""));
    }

    @Test
    void testRemovePickUp() {
        Stop stop = new Stop(1);

        stop.addPickUp("R1");
        stop.removePickUp("R1");

        assertTrue(stop.getPickUp().isEmpty());
    }

    @Test
    void testRemoveDropOff() {
        Stop stop = new Stop(1);

        stop.addDropOff("R1");
        stop.removeDropOff("R1");

        assertTrue(stop.getDropOff().isEmpty());
    }

    @Test
    void testGettersReturnCopies() {
        Stop stop = new Stop(1);

        stop.addPickUp("R1");
        stop.addDropOff("R2");

        stop.getPickUp().clear();
        stop.getDropOff().clear();

        assertEquals(1, stop.getPickUp().size());
        assertEquals(1, stop.getDropOff().size());
    }
}
