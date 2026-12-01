package control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PathTest {

    private void waitUntilFinished(Elevator elevator)
            throws InterruptedException {

        long timeout = System.currentTimeMillis() + 30000;

        while (System.currentTimeMillis() < timeout) {
            if (elevator.getStops().isEmpty()
                    && elevator.getStatus()
                    == Elevator.ElevatorStatus.IDLE) {
                return;
            }

            Thread.sleep(100);
        }

        fail("Elevator did not finish its route in time");
    }

    @Test
    void testExecuteRouteWithNullElevator() {
        assertThrows(IllegalArgumentException.class,
                () -> Path.executeRoute(null, 0, 2));
    }

    @Test
    void testExecuteRouteToHigherFloor()
            throws InterruptedException {

        Elevator elevator = new Elevator("A", 0, 2, 12);

        Stop pickup = new Stop(0);
        pickup.addPickUp("R1");
        elevator.addStop(pickup);

        Stop destination = new Stop(2);
        destination.addDropOff("R1");
        elevator.addStop(destination);

        Path.executeRoute(elevator, 0, 2);

        waitUntilFinished(elevator);

        assertEquals(2, elevator.getCurrentFloor());
        assertEquals(0, elevator.getLoad());
        assertEquals(Elevator.Direction.IDLE, elevator.getDirection());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
        assertEquals(Elevator.DoorState.CLOSED, elevator.getDoors());
        assertTrue(elevator.getStops().isEmpty());
    }

    @Test
    void testExecuteRouteToLowerFloor()
            throws InterruptedException {

        Elevator elevator = new Elevator("B", 0, 2, 12);
        elevator.setCurrentFloor(2);

        Stop pickup = new Stop(2);
        pickup.addPickUp("R2");
        elevator.addStop(pickup);

        Stop destination = new Stop(0);
        destination.addDropOff("R2");
        elevator.addStop(destination);

        Path.executeRoute(elevator, 2, 0);

        waitUntilFinished(elevator);

        assertEquals(0, elevator.getCurrentFloor());
        assertEquals(0, elevator.getLoad());
        assertEquals(Elevator.Direction.IDLE, elevator.getDirection());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
        assertEquals(Elevator.DoorState.CLOSED, elevator.getDoors());
    }

    @Test
    void testExecuteRouteWithIntermediateStop()
            throws InterruptedException {

        Elevator elevator = new Elevator("A", 0, 3, 12);

        Stop first = new Stop(0);
        first.addPickUp("R1");
        elevator.addStop(first);

        Stop intermediate = new Stop(1);
        intermediate.addPickUp("R2");
        elevator.addStop(intermediate);

        Stop destination1 = new Stop(2);
        destination1.addDropOff("R1");
        elevator.addStop(destination1);

        Stop destination2 = new Stop(3);
        destination2.addDropOff("R2");
        elevator.addStop(destination2);

        Path.executeRoute(elevator, 0, 3);

        waitUntilFinished(elevator);

        assertEquals(3, elevator.getCurrentFloor());
        assertEquals(0, elevator.getLoad());
        assertTrue(elevator.getStops().isEmpty());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
    }

    @Test
    void testExecuteRouteWithNoStops() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        Path.executeRoute(elevator, 0, 2);

        assertEquals(0, elevator.getCurrentFloor());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
    }
}
