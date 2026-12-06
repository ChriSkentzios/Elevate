package control;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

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
    void testEventsAreReportedInOrderWithTheirTime()
            throws InterruptedException {

        // Ο S δεν τον κινεί κανένα άλλο test, οπότε κρατάμε μόνο τα δικά
        // του γεγονότα, ακόμα κι αν άλλοι ανελκυστήρες κινούνται ακόμα.
        List<ElevatorEvent> events = new CopyOnWriteArrayList<>();
        CountDownLatch idle = new CountDownLatch(1);

        Path.setEventListener(event -> {
            if (event.elevator().equals("S")) {
                events.add(event);
                if (event.event() == ElevatorEvent.Type.IDLE) {
                    idle.countDown();
                }
            }
        });

        try {
            Elevator elevator = new Elevator("S", 0, 2, 12);

            Stop pickup = new Stop(0);
            pickup.addPickUp("EV1");
            elevator.addStop(pickup);

            Stop destination = new Stop(1);
            destination.addDropOff("EV1");
            elevator.addStop(destination);

            Path.executeRoute(elevator, 0, 1);

            assertTrue(idle.await(30, TimeUnit.SECONDS),
                    "Elevator did not report IDLE in time");
        } finally {
            Path.setEventListener(null);
        }

        assertEquals(3, events.size());

        assertEquals(ElevatorEvent.Type.PICKED_UP, events.get(0).event());
        assertEquals("EV1", events.get(0).requestId());
        assertEquals(0, events.get(0).floor());

        assertEquals(ElevatorEvent.Type.DROPPED_OFF, events.get(1).event());
        assertEquals("EV1", events.get(1).requestId());
        assertEquals(1, events.get(1).floor());

        assertEquals(ElevatorEvent.Type.IDLE, events.get(2).event());
        assertNull(events.get(2).requestId());
        assertEquals(1, events.get(2).floor());

        // Ο χρόνος είναι η στιγμή του γεγονότος: ανάμεσα στην παραλαβή και
        // την αποβίβαση μεσολαβούν ένας όροφος (1,9 s) και πόρτες (3 s).
        assertTrue(events.get(1).timeMs() - events.get(0).timeMs() >= 4900);
        assertTrue(events.get(2).timeMs() >= events.get(1).timeMs());
    }

    @Test
    void testFailingListenerDoesNotStopTheElevator()
            throws InterruptedException {

        Path.setEventListener(event -> {
            throw new IllegalStateException("listener failed");
        });

        try {
            Elevator elevator = new Elevator("S", 0, 2, 12);

            Stop pickup = new Stop(0);
            pickup.addPickUp("EV2");
            elevator.addStop(pickup);

            Stop destination = new Stop(1);
            destination.addDropOff("EV2");
            elevator.addStop(destination);

            Path.executeRoute(elevator, 0, 1);

            waitUntilFinished(elevator);

            assertEquals(1, elevator.getCurrentFloor());
            assertEquals(0, elevator.getLoad());
        } finally {
            Path.setEventListener(null);
        }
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
