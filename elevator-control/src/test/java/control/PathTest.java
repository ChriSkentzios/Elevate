package control;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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

    // Καταγράφει τα γεγονότα ενός μόνο ανελκυστήρα ως "ΤΥΠΟΣ id@όροφος".
    private static List<String> recordEvents(String elevatorName) {
        List<String> events = new CopyOnWriteArrayList<>();

        Path.setEventListener(event -> {
            if (event.elevator().equals(elevatorName)
                    && event.event() != ElevatorEvent.Type.IDLE) {
                events.add(event.event() + " " + event.requestId()
                        + "@" + event.floor());
            }
        });

        return events;
    }

    private static void addRequest(Elevator elevator, String requestId,
                                   int startFloor, int destFloor) {
        addStops(elevator, requestId, startFloor, destFloor);
        Path.executeRoute(elevator, startFloor, destFloor);
    }

    private static void addStops(Elevator elevator, String requestId,
                                 int startFloor, int destFloor) {
        synchronized (elevator) {
            Stop pickup = new Stop(startFloor);
            pickup.addPickUp(requestId);
            elevator.addStop(pickup);

            Stop destination = new Stop(destFloor);
            destination.addDropOff(requestId);
            elevator.addStop(destination);
        }
    }

    private static void waitUntilFloor(Elevator elevator, int floor)
            throws InterruptedException {

        long timeout = System.currentTimeMillis() + 15000;

        while (System.currentTimeMillis() < timeout) {
            if (elevator.getCurrentFloor() == floor) {
                return;
            }

            Thread.sleep(20);
        }

        fail("Elevator did not reach floor " + floor + " in time");
    }

    // Νέο αίτημα από όροφο που ο ανελκυστήρας μόλις άφησε, με προορισμό
    // τη στάση όπου ήδη πηγαίνει: η αποβίβαση του νέου επιβάτη μπαίνει
    // στην ίδια στάση πριν εκείνος μπει στον ανελκυστήρα.
    @Test
    void testRequestFromFloorAlreadyLeftIsServedLater()
            throws InterruptedException {

        List<String> events = recordEvents("R");

        try {
            Elevator elevator = new Elevator("R", 0, 2, 12);

            addRequest(elevator, "P1", 0, 2);
            waitUntilFloor(elevator, 1);
            addRequest(elevator, "P2", 0, 2);

            waitUntilFinished(elevator);

            assertEquals(List.of(
                    "PICKED_UP P1@0",
                    "DROPPED_OFF P1@2",
                    "PICKED_UP P2@0",
                    "DROPPED_OFF P2@2"), events);
            assertEquals(2, elevator.getCurrentFloor());
            assertEquals(0, elevator.getLoad());
        } finally {
            Path.setEventListener(null);
        }
    }

    // Ο ανελκυστήρας περνά από όροφο όπου θα αποβιβαστεί κάποιος που
    // δεν έχει μπει ακόμα: δεν σταματά εκεί, τον παίρνει πρώτα.
    @Test
    void testPassesDropOffOfPassengerNotYetInside()
            throws InterruptedException {

        List<String> events = recordEvents("Q");

        try {
            Elevator elevator = new Elevator("Q", 0, 2, 12);

            addRequest(elevator, "P3", 0, 2);
            waitUntilFloor(elevator, 1);
            addRequest(elevator, "P4", 2, 1);

            waitUntilFinished(elevator);

            assertEquals(List.of(
                    "PICKED_UP P3@0",
                    "DROPPED_OFF P3@2",
                    "PICKED_UP P4@2",
                    "DROPPED_OFF P4@1"), events);
            assertEquals(1, elevator.getCurrentFloor());
            assertEquals(0, elevator.getLoad());
        } finally {
            Path.setEventListener(null);
        }
    }

    // Καταγράφει όλα τα γεγονότα ενός ανελκυστήρα, και το IDLE.
    private static List<ElevatorEvent> recordAllEvents(String elevatorName) {
        List<ElevatorEvent> events = new CopyOnWriteArrayList<>();

        Path.setEventListener(event -> {
            if (event.elevator().equals(elevatorName)) {
                events.add(event);
            }
        });

        return events;
    }

    // Με ανοιχτές πόρτες η νέα ανάθεση μπαίνει αμέσως, και ο επιβάτης που
    // περιμένει στον ίδιο όροφο προλαβαίνει να μπει.
    @Test
    void testAcceptsRequestWhileDoorsAreOpen()
            throws InterruptedException {

        List<String> events = recordEvents("L");

        try {
            Elevator elevator = new Elevator("L", 0, 2, 12);
            addRequest(elevator, "L1", 0, 1);

            long timeout = System.currentTimeMillis() + 2000;

            while (elevator.getDoors() != Elevator.DoorState.OPEN
                    && System.currentTimeMillis() < timeout) {
                Thread.sleep(10);
            }

            long start = System.currentTimeMillis();
            addRequest(elevator, "L2", 0, 1);
            assertTrue(System.currentTimeMillis() - start < 1000,
                    "The request waited for the doors to close");

            waitUntilFinished(elevator);

            assertEquals(List.of(
                    "PICKED_UP L1@0",
                    "PICKED_UP L2@0",
                    "DROPPED_OFF L1@1",
                    "DROPPED_OFF L2@1"), events);
        } finally {
            Path.setEventListener(null);
        }
    }

    // Reset ενώ κινείται: σταματά αμέσως, ξαναγυρνά στον όροφο 0 και δεν
    // στέλνει κανένα γεγονός για το παλιό αίτημα.
    @Test
    void testResetStopsMovingElevatorWithoutEvents()
            throws InterruptedException {

        List<ElevatorEvent> events = recordAllEvents("P");

        try {
            Elevator elevator = new Elevator("P", 0, 5, 12);

            addRequest(elevator, "RS1", 3, 5);
            waitUntilFloor(elevator, 1);

            Path.reset(elevator);

            assertEquals(0, elevator.getCurrentFloor());
            assertTrue(elevator.getStops().isEmpty());
            assertEquals(0, elevator.getLoad());
            assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
            assertEquals(Elevator.Direction.IDLE, elevator.getDirection());

            // Περισσότερο από τον χρόνο ενός ορόφου: δεν κουνιέται πια.
            Thread.sleep(2500);

            assertEquals(0, elevator.getCurrentFloor());
            assertEquals(List.of(), events);
        } finally {
            Path.setEventListener(null);
        }
    }

    // Reset με ανοιχτές πόρτες: δεν περιμένει να κλείσουν, και ο επιβάτης
    // δεν μπαίνει. Μετά το ίδιο id γίνεται ξανά δεκτό.
    @Test
    void testResetWithOpenDoorsAndSameRequestAgain()
            throws InterruptedException {

        List<ElevatorEvent> events = recordAllEvents("O");

        try {
            Elevator elevator = new Elevator("O", 0, 2, 12);

            addRequest(elevator, "1", 0, 1);

            long timeout = System.currentTimeMillis() + 5000;
            while (elevator.getDoors() != Elevator.DoorState.OPEN
                    && System.currentTimeMillis() < timeout) {
                Thread.sleep(10);
            }
            assertEquals(Elevator.DoorState.OPEN, elevator.getDoors());

            long start = System.currentTimeMillis();
            Path.reset(elevator);
            assertTrue(System.currentTimeMillis() - start < 1000,
                    "Reset waited for the doors");

            assertEquals(Elevator.DoorState.CLOSED, elevator.getDoors());
            assertEquals(0, elevator.getLoad());
            assertEquals(List.of(), events);

            addRequest(elevator, "1", 0, 1);
            waitUntilFinished(elevator);

            assertEquals(1, elevator.getCurrentFloor());
            assertEquals(3, events.size());
            assertEquals(ElevatorEvent.Type.PICKED_UP, events.get(0).event());
            assertEquals(ElevatorEvent.Type.DROPPED_OFF, events.get(1).event());
            assertEquals(ElevatorEvent.Type.IDLE, events.get(2).event());
        } finally {
            Path.setEventListener(null);
        }
    }

    @Test
    void testResetOfIdleElevator() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        Path.reset(elevator);

        assertEquals(0, elevator.getCurrentFloor());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
        assertThrows(IllegalArgumentException.class,
                () -> Path.reset(null));
    }

    @Test
    void testExecuteRouteWithNoStops() {
        Elevator elevator = new Elevator("A", 0, 2, 12);

        Path.executeRoute(elevator, 0, 2);

        assertEquals(0, elevator.getCurrentFloor());
        assertEquals(Elevator.ElevatorStatus.IDLE, elevator.getStatus());
    }

    // Αναθέσεις από πολλά νήματα όσο κινείται: παραδίδονται όλες, και το
    // νήμα κίνησης δεν ψάχνει ποτέ τις στάσεις χωρίς το κλείδωμα.
    @Test
    void testConcurrentRequestsNeverStopTheElevator()
            throws InterruptedException {

        AtomicBoolean readWithoutLock = new AtomicBoolean();
        Elevator elevator = new Elevator("M", 0, 2, 12) {
            @Override
            public Stop getStopAtFloor(int floor) {
                if (!Thread.holdsLock(this)) {
                    readWithoutLock.set(true);
                }
                return super.getStopAtFloor(floor);
            }
        };
        List<String> events = recordEvents("M");

        try {
            List<Thread> threads = new ArrayList<>();

            for (int i = 0; i < 12; i++) {
                String requestId = "M" + i;
                int startFloor = i % 3;
                Thread thread = new Thread(() -> addRequest(elevator,
                        requestId, startFloor, (startFloor + 1) % 3));
                threads.add(thread);
                thread.start();
                Thread.sleep(200);
            }

            for (Thread thread : threads) {
                thread.join();
            }

            long timeout = System.currentTimeMillis() + 60000;

            while (events.size() < 24
                    && System.currentTimeMillis() < timeout) {
                Thread.sleep(100);
            }

            assertEquals(24, events.size());
            assertFalse(readWithoutLock.get());
        } finally {
            Path.setEventListener(null);
        }
    }

    // Βραδινή κίνηση: όλοι κατεβαίνουν. Πρώτα ο πιο ψηλός, οι άλλοι στον
    // γυρισμό, με μία διαδρομή.
    @Test
    void testTakesHighestPassengerFirstWhenAllGoDown()
            throws InterruptedException {

        List<String> events = recordEvents("K");

        try {
            Elevator elevator = new Elevator("K", 0, 3, 12);

            synchronized (elevator) {
                addStops(elevator, "K1", 1, 0);
                addStops(elevator, "K2", 2, 0);
                addStops(elevator, "K3", 3, 0);
            }

            Path.executeRoute(elevator, 1, 0);
            waitUntilFinished(elevator);

            assertEquals(List.of(
                    "PICKED_UP K3@3",
                    "PICKED_UP K2@2",
                    "PICKED_UP K1@1",
                    "DROPPED_OFF K1@0",
                    "DROPPED_OFF K2@0",
                    "DROPPED_OFF K3@0"), events);
        } finally {
            Path.setEventListener(null);
        }
    }

    // Όποιος ανεβαίνει μπαίνει στον δρόμο προς τα πάνω· όποιος κατεβαίνει
    // περιμένει τον γυρισμό.
    @Test
    void testLeavesDownPassengerForTheReturn()
            throws InterruptedException {

        List<String> events = recordEvents("J");

        try {
            Elevator elevator = new Elevator("J", 0, 3, 12);

            synchronized (elevator) {
                addStops(elevator, "J1", 0, 3);
                addStops(elevator, "J2", 1, 0);
                addStops(elevator, "J3", 2, 3);
            }

            Path.executeRoute(elevator, 0, 3);
            waitUntilFinished(elevator);

            assertEquals(List.of(
                    "PICKED_UP J1@0",
                    "PICKED_UP J3@2",
                    "DROPPED_OFF J1@3",
                    "DROPPED_OFF J3@3",
                    "PICKED_UP J2@1",
                    "DROPPED_OFF J2@0"), events);
        } finally {
            Path.setEventListener(null);
        }
    }
}
