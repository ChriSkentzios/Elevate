package control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorTest {

    @Test
    void testElevatorInitialization() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        assertEquals("A", elevator.getElevatorName());
        assertEquals(0, elevator.getElevatorId());
        assertEquals(0, elevator.getCurrentFloor());
        assertEquals(Elevator.Direction.IDLE, elevator.getDirection());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
        assertEquals(Elevator.DoorState.CLOSED, elevator.getDoors());
        assertEquals(12, elevator.getCapacity());
        assertEquals(0, elevator.getLoad());
    }

    @Test
    void testInvalidElevatorName() {
        assertThrows(IllegalArgumentException.class,
                () -> new Elevator("U", 0, 2, 12));
        assertThrows(IllegalArgumentException.class,
                () -> new Elevator("a", 0, 2, 12));
        assertThrows(IllegalArgumentException.class,
                () -> new Elevator("AB", 0, 2, 12));
    }

    @Test
    void testElevatorIdFollowsTheLetter() {
        assertEquals(2, new Elevator("C", 0, 2, 12).getElevatorId());
        assertEquals(19, new Elevator("T", 0, 2, 12).getElevatorId());
    }

    @Test
    void testInvalidFloorRange() {
        assertThrows(IllegalArgumentException.class,
                () -> new Elevator("A", 2, 2, 12));
    }

    @Test
    void testInvalidCapacity() {
        assertThrows(IllegalArgumentException.class,
                () -> new Elevator("A", 0, 2, 0));
    }

    @Test
    void testAddPassenger() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.addPassenger("R1");

        assertEquals(1, elevator.getLoad());
        assertTrue(elevator.getOnboard().contains("R1"));
    }

    @Test
    void testDuplicatePassenger() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.addPassenger("R1");

        assertThrows(IllegalArgumentException.class,
                () -> elevator.addPassenger("R1"));
    }

    @Test
    void testElevatorCapacity() {
        Elevator elevator = new Elevator("A", 0, 2, 1);

        elevator.addPassenger("R1");

        assertThrows(IllegalStateException.class,
                () -> elevator.addPassenger("R2"));
    }

    @Test
    void testRemovePassenger() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.addPassenger("R1");
        elevator.removePassenger("R1");

        assertEquals(0, elevator.getLoad());
    }

    @Test
    void testRemoveNonExistingPassenger() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        assertThrows(IllegalArgumentException.class,
                () -> elevator.removePassenger("R1"));
    }

    @Test
    void testMoveUp() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.setDirection(Elevator.Direction.UP);
        elevator.setStatus(Elevator.ElevatorStatus.MOVING);
        elevator.moveOneFloor();

        assertEquals(1, elevator.getCurrentFloor());
    }

    @Test
    void testMoveDown() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.setCurrentFloor(2);
        elevator.setDirection(Elevator.Direction.DOWN);
        elevator.setStatus(Elevator.ElevatorStatus.MOVING);
        elevator.moveOneFloor();

        assertEquals(1, elevator.getCurrentFloor());
    }

    @Test
    void testCannotMoveWithOpenDoors() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.setDoors(Elevator.DoorState.OPEN);
        elevator.setDirection(Elevator.Direction.UP);
        elevator.setStatus(Elevator.ElevatorStatus.IDLE);

        assertThrows(IllegalStateException.class,
                elevator::moveOneFloor);
    }

    @Test
    void testResetStartsAgainFromTheLowestFloor() {
        Elevator elevator = new Elevator("A", 0, 5, 12);

        elevator.addPassenger("1");
        Stop stop = new Stop(4);
        stop.addDropOff("1");
        elevator.addStop(stop);
        elevator.setCurrentFloor(3);
        elevator.setDirection(Elevator.Direction.UP);
        elevator.setDoors(Elevator.DoorState.OPEN);
        elevator.setStatus(Elevator.ElevatorStatus.DOORS_OPEN);

        elevator.reset();

        assertEquals(0, elevator.getCurrentFloor());
        assertEquals(0, elevator.getLoad());
        assertTrue(elevator.getStops().isEmpty());
        assertEquals(Elevator.Direction.IDLE, elevator.getDirection());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
        assertEquals(Elevator.DoorState.CLOSED, elevator.getDoors());
    }

    @Test
    void testCannotOpenDoorsWhileMoving() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        elevator.setDirection(Elevator.Direction.UP);
        elevator.setStatus(Elevator.ElevatorStatus.MOVING);

        assertThrows(IllegalStateException.class,
                () -> elevator.setDoors(Elevator.DoorState.OPEN));
    }

    @Test
    void testStatusLineShowsFloorStateAndNextStops() {
        Elevator elevator = new Elevator("A", 0, 9, 12);
        assertEquals("A | όροφος 0 | IDLE | στάσεις: -",
                elevator.getStatusLine());

        // Δύο που κατεβαίνουν: πρώτα ο πιο ψηλός, ο 8 στον γυρισμό.
        addRequest(elevator, "1", 9, 0);
        addRequest(elevator, "2", 8, 1);
        elevator.setCurrentFloor(4);
        elevator.setDirection(Elevator.Direction.UP);
        elevator.setStatus(Elevator.ElevatorStatus.MOVING);
        assertEquals("A | όροφος 4 | UP | στάσεις: 9, 8, 1, 0",
                elevator.getStatusLine());

        // Ένας που ανεβαίνει εξυπηρετείται στον δρόμο προς τα πάνω.
        addRequest(elevator, "3", 5, 7);
        assertEquals("A | όροφος 4 | UP | στάσεις: 5, 7, 9, 8, 1, 0",
                elevator.getStatusLine());

        // Η γραμμή δεν αλλάζει τον ανελκυστήρα.
        assertEquals(4, elevator.getCurrentFloor());
        assertEquals(6, elevator.getStops().size());
    }

    private void addRequest(
            Elevator elevator, String requestId, int from, int to) {
        Stop pickUp = new Stop(from);
        pickUp.addPickUp(requestId);
        elevator.addStop(pickUp);

        Stop dropOff = new Stop(to);
        dropOff.addDropOff(requestId);
        elevator.addStop(dropOff);
    }
}
