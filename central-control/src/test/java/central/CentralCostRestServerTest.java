package central;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CentralCostRestServerTest {

    private CentralCostRestServer.RequestService service;

    @BeforeEach
    void setUp() {
        clearSharedState();
        service = new CentralCostRestServer.RequestService();
    }

    @AfterEach
    void tearDown() {
        clearSharedState();
    }

    // Η ουρά και η διαθεσιμότητα είναι κοινές (static) για όλα τα tests.
    private void clearSharedState() {
        while (!WaitingQueue.EmptyQueue()) {
            WaitingQueue.removeRequest();
        }
        // Ξανά 2 ανελκυστήρες, άδειοι: όπως τους περιμένουν τα υπόλοιπα tests.
        ElevatorAvailability.configure(2);
    }

    // Γεμίζει και τους δύο ανελκυστήρες: 12 επιβάτες ο καθένας.
    private void fillBothElevators() {
        for (int i = 0; i < 24; i++) {
            assertEquals("ASSIGNED", service.newRequest(0, 2).status);
        }
    }

    @Test
    void shouldSendAssignedRequestWithIdAsText() {

        CentralCostRestServer.RequestRecord record =
                new CentralCostRestServer.RequestRecord(1, 0, 2, "ASSIGNED", "A");

        assertEquals("{\"requestId\": \"1\", \"status\": \"ASSIGNED\", \"elevator\": \"A\"}",
                record.toJson());
    }

    @Test
    void shouldSendWaitingRequestWithNullElevator() {

        CentralCostRestServer.RequestRecord record =
                new CentralCostRestServer.RequestRecord(2, 0, 2, "WAITING", null);

        assertEquals("{\"requestId\": \"2\", \"status\": \"WAITING\", \"elevator\": null}",
                record.toJson());
    }

    // -------------------- extractInt --------------------

    @Test
    void shouldReadWholeNumberField() {

        assertEquals(2, CentralCostRestServer.extractInt(
                "{\"startFloor\": 0, \"destinationFloor\": 2}", "destinationFloor"));
    }

    @Test
    void shouldReadNegativeNumber() {

        assertEquals(-1, CentralCostRestServer.extractInt("{\"startFloor\": -1}", "startFloor"));
    }

    @Test
    void shouldReturnNullWhenFieldIsMissing() {

        assertNull(CentralCostRestServer.extractInt("{\"from\": 0}", "startFloor"));
    }

    @Test
    void shouldReturnNullForEmptyBody() {

        assertNull(CentralCostRestServer.extractInt("", "startFloor"));
        assertNull(CentralCostRestServer.extractInt(null, "startFloor"));
    }

    @Test
    void shouldReturnNullWhenFieldIsText() {

        assertNull(CentralCostRestServer.extractInt("{\"startFloor\": \"2\"}", "startFloor"));
    }

    @Test
    void shouldReturnNullForDecimalNumber() {

        assertNull(CentralCostRestServer.extractInt("{\"startFloor\": 2.5}", "startFloor"));
    }

    @Test
    void shouldReturnNullWhenNumberIsTooLarge() {

        assertNull(CentralCostRestServer.extractInt("{\"startFloor\": 99999999999}", "startFloor"));
    }

    // -------------------- validateFloors --------------------

    @Test
    void shouldAcceptValidFloors() {

        assertNull(CentralCostRestServer.validateFloors(0, 2, 3));
    }

    @Test
    void shouldRejectMissingStartFloor() {

        assertEquals("startFloor is missing or is not a whole number.",
                CentralCostRestServer.validateFloors(null, 2, 3));
    }

    @Test
    void shouldRejectMissingDestinationFloor() {

        assertEquals("destinationFloor is missing or is not a whole number.",
                CentralCostRestServer.validateFloors(0, null, 3));
    }

    @Test
    void shouldRejectNegativeFloor() {

        assertEquals("Floor -1 does not exist.",
                CentralCostRestServer.validateFloors(-1, 2, 3));
        assertEquals("Floor -3 does not exist.",
                CentralCostRestServer.validateFloors(0, -3, 3));
    }

    @Test
    void shouldRejectSameStartAndDestination() {

        assertEquals("Start floor and destination floor must differ.",
                CentralCostRestServer.validateFloors(2, 2, 3));
    }

    @Test
    void shouldRejectFloorAboveTheBuilding() {

        assertEquals("Floor 3 does not exist.",
                CentralCostRestServer.validateFloors(0, 3, 3));
        assertEquals("Floor 5 does not exist.",
                CentralCostRestServer.validateFloors(5, 1, 3));
    }

    // -------------------- extractString --------------------

    @Test
    void shouldReadTextField() {

        assertEquals("DROPPED_OFF", CentralCostRestServer.extractString(
                "{\"elevator\": \"A\", \"event\": \"DROPPED_OFF\"}", "event"));
    }

    @Test
    void shouldReturnNullWhenTextFieldIsMissingOrNotText() {

        assertNull(CentralCostRestServer.extractString("{\"elevator\": \"A\"}", "event"));
        assertNull(CentralCostRestServer.extractString("{\"elevator\": 1}", "elevator"));
        assertNull(CentralCostRestServer.extractString(null, "event"));
    }

    // -------------------- assignment --------------------

    @Test
    void shouldAssignFreeElevator() {

        CentralCostRestServer.RequestRecord record = service.newRequest(0, 2);

        assertEquals(1, record.requestId);
        assertEquals("ASSIGNED", record.status);
        assertEquals("A", record.elevator);
    }

    @Test
    void shouldWaitWhenAllElevatorsAreFull() {

        fillBothElevators();

        CentralCostRestServer.RequestRecord record = service.newRequest(0, 2);

        assertEquals("WAITING", record.status);
        assertNull(record.elevator);
    }

    @Test
    void shouldAssignWaitingRequestAfterDropOff() {

        fillBothElevators();
        CentralCostRestServer.RequestRecord waiting = service.newRequest(0, 2);

        assertNull(service.handleEvent("A", "DROPPED_OFF", "1", 2));

        assertEquals("ASSIGNED", service.get(waiting.requestId).status);
        assertEquals("A", service.get(waiting.requestId).elevator);
    }

    @Test
    void shouldServeWaitingRequestsInOrder() {

        fillBothElevators();
        CentralCostRestServer.RequestRecord first = service.newRequest(0, 2);
        CentralCostRestServer.RequestRecord second = service.newRequest(1, 2);

        // Τα αιτήματα μοιράζονται εναλλάξ: το 2 είναι του B.
        service.handleEvent("B", "DROPPED_OFF", "2", 2);

        assertEquals("ASSIGNED", service.get(first.requestId).status);
        assertEquals("B", service.get(first.requestId).elevator);
        assertEquals("WAITING", service.get(second.requestId).status);
    }

    @Test
    void shouldNotFillTheQueueWithServedRequests() {

        // Παλιότερα κάθε αίτημα έμενε για πάντα στην ουρά, που γέμιζε στα 50.
        for (int i = 0; i < 60; i++) {
            CentralCostRestServer.RequestRecord record = service.newRequest(0, 2);

            assertEquals("ASSIGNED", record.status);
            assertNull(service.handleEvent(record.elevator, "DROPPED_OFF",
                    String.valueOf(record.requestId), 2));
        }
    }

    @Test
    void shouldThrowWhenWaitingQueueIsFull() {

        fillBothElevators();
        for (int i = 0; i < 50; i++) {
            assertEquals("WAITING", service.newRequest(0, 2).status);
        }

        assertThrows(IllegalStateException.class, () -> service.newRequest(0, 2));
    }

    @Test
    void shouldSendWaitingThenAssignedJson() {

        fillBothElevators();
        CentralCostRestServer.RequestRecord waiting = service.newRequest(0, 2);

        assertEquals("{\"requestId\": \"25\", \"status\": \"WAITING\", \"elevator\": null}",
                service.requestJson(waiting.requestId));

        service.handleEvent("A", "DROPPED_OFF", "1", 2);

        assertEquals("{\"requestId\": \"25\", \"status\": \"ASSIGNED\", \"elevator\": \"A\"}",
                service.requestJson(waiting.requestId));
    }

    @Test
    void shouldReturnNullJsonForUnknownRequest() {

        assertNull(service.requestJson(99));
    }

    // -------------------- events --------------------

    @Test
    void shouldAcceptPickedUpAndIdleEvents() {

        service.newRequest(0, 2);

        assertNull(service.handleEvent("A", "PICKED_UP", "1", 0));
        assertNull(service.handleEvent("B", "IDLE", null, 0));
    }

    @Test
    void shouldRejectUnknownElevator() {

        assertEquals("Unknown elevator.", service.handleEvent("C", "DROPPED_OFF", "1", 2));
        assertEquals("Unknown elevator.", service.handleEvent("AB", "DROPPED_OFF", "1", 2));
        assertEquals("Unknown elevator.", service.handleEvent(null, "DROPPED_OFF", "1", 2));
    }

    @Test
    void shouldRejectUnknownEvent() {

        assertEquals("Unknown event.", service.handleEvent("A", "FLY", "1", 2));
        assertEquals("Unknown event.", service.handleEvent("A", null, "1", 2));
    }

    @Test
    void shouldRejectMissingOrUnknownFloor() {

        service.newRequest(0, 2);

        assertEquals("floor is missing or does not exist.", service.handleEvent("A", "PICKED_UP", "1", null));
        assertEquals("floor is missing or does not exist.", service.handleEvent("A", "PICKED_UP", "1", -1));
        assertEquals("floor is missing or does not exist.", service.handleEvent("A", "IDLE", null, 3));
    }

    @Test
    void shouldRejectPassengerEventWithoutKnownRequest() {

        service.newRequest(0, 2);

        assertEquals("requestId is missing.", service.handleEvent("A", "DROPPED_OFF", null, 2));
        assertEquals("Unknown request.", service.handleEvent("A", "DROPPED_OFF", "99", 2));
        assertEquals("Unknown request.", service.handleEvent("A", "PICKED_UP", "abc", 0));
    }

    @Test
    void shouldRejectEventForRequestOfAnotherElevator() {

        service.newRequest(0, 2);

        assertEquals("Request 1 is not assigned to elevator B.",
                service.handleEvent("B", "DROPPED_OFF", "1", 2));
        assertEquals(1, ElevatorAvailability.getPeople(0));
    }

    @Test
    void shouldRejectEventForWaitingRequest() {

        fillBothElevators();
        service.newRequest(0, 2);

        assertEquals("Request 25 is not assigned to elevator A.",
                service.handleEvent("A", "DROPPED_OFF", "25", 2));
    }

    @Test
    void shouldReleaseTheSeatOnlyOnceForRepeatedDropOff() {

        // 1 και 3 στον A, 2 στον B.
        service.newRequest(0, 2);
        service.newRequest(0, 2);
        service.newRequest(0, 2);
        assertEquals(2, ElevatorAvailability.getPeople(0));

        assertNull(service.handleEvent("A", "DROPPED_OFF", "1", 2));
        assertNull(service.handleEvent("A", "DROPPED_OFF", "1", 2));

        assertEquals(1, ElevatorAvailability.getPeople(0));
    }

    @Test
    void shouldLearnTheElevatorPositionFromEvents() {

        service = new CentralCostRestServer.RequestService(2, 10);
        service.newRequest(0, 9);

        assertNull(service.handleEvent("A", "DROPPED_OFF", "1", 9));
        assertEquals("[{\"id\": \"A\", \"floor\": 9, \"direction\": \"IDLE\", \"status\": \"STOPPED\","
                        + " \"passengers\": 0, \"capacity\": 12, \"free\": 12},"
                        + " {\"id\": \"B\", \"floor\": 0, \"direction\": \"IDLE\", \"status\": \"IDLE\","
                        + " \"passengers\": 0, \"capacity\": 12, \"free\": 12}]",
                service.elevatorsJson());

        // Ο A είναι τώρα στον 9: ένα αίτημα από τον 8 πηγαίνει σε αυτόν, ενώ
        // ένα από τον 1 στον B, που έμεινε στον 0.
        assertEquals("A", service.newRequest(8, 0).elevator);
        assertEquals("B", service.newRequest(1, 5).elevator);

        assertNull(service.handleEvent("A", "IDLE", null, 4));
        assertTrue(service.elevatorsJson().startsWith(
                "[{\"id\": \"A\", \"floor\": 4, \"direction\": \"IDLE\", \"status\": \"IDLE\","
                        + " \"passengers\": 1,"));
    }

    // -------------------- dispatch --------------------

    @Test
    void shouldDispatchEveryNewAssignment() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        service = new CentralCostRestServer.RequestService(2, 10, dispatcher);

        service.newRequest(3, 7);

        assertEquals(java.util.List.of(new Dispatcher.Assignment("A", 1, 3, 7)), dispatcher.sent);
    }

    @Test
    void shouldNotDispatchWaitingRequestUntilItIsAssigned() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        service = new CentralCostRestServer.RequestService(2, 3, dispatcher);
        fillBothElevators();
        service.newRequest(1, 2);
        assertEquals(24, dispatcher.sent.size());

        service.handleEvent("A", "DROPPED_OFF", "1", 2);

        assertEquals(new Dispatcher.Assignment("A", 25, 1, 2), dispatcher.sent.get(24));
    }

    @Test
    void shouldReleaseTheSeatWhenDispatchFails() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        service = new CentralCostRestServer.RequestService(2, 3, dispatcher);
        fillBothElevators();
        CentralCostRestServer.RequestRecord waiting = service.newRequest(0, 2);

        service.dispatchFailed(dispatcher.sent.get(0));

        // Το 1 ξαναμπαίνει στην ουρά. Ο A δεν παίρνει αναθέσεις μέχρι να
        // απαντήσει το /status του, οπότε περιμένουν και τα δύο.
        assertEquals("WAITING", service.get(1).status);
        assertNull(service.get(1).elevator);
        assertEquals("WAITING", service.get(waiting.requestId).status);
        assertEquals(11, ElevatorAvailability.getPeople(0));

        // Ο A απαντά ότι λειτουργεί: η θέση πάει σε όποιο αίτημα περίμενε πρώτο.
        service.statusReceived(0, new StatusPoller.Status(0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE, List.of()));
        assertEquals("A", service.get(waiting.requestId).elevator);
        assertEquals("WAITING", service.get(1).status);

        // Ένα DROPPED_OFF του 1 που έρθει αργότερα δεν ελευθερώνει δεύτερη θέση.
        assertEquals("Request 1 is not assigned to elevator A.",
                service.handleEvent("A", "DROPPED_OFF", "1", 2));
        assertEquals(12, ElevatorAvailability.getPeople(0));
    }

    @Test
    void shouldGiveAFailedRequestToAnotherElevator() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        service = new CentralCostRestServer.RequestService(2, 3, dispatcher);
        service.newRequest(0, 2);
        assertEquals("A", service.get(1).elevator);

        service.dispatchFailed(dispatcher.sent.get(0));

        assertEquals("ASSIGNED", service.get(1).status);
        assertEquals("B", service.get(1).elevator);
        assertEquals("B", dispatcher.sent.get(1).elevator());
        assertEquals(0, ElevatorAvailability.getPeople(0));
    }

    @Test
    void shouldNotChooseAnElevatorThatDoesNotAnswer() {

        service = new CentralCostRestServer.RequestService(2, 3);

        // Ο A δεν απαντά: ο επιβάτης βλέπει από την αρχή τον B.
        service.statusMissing(0);
        assertEquals("B", service.newRequest(0, 2).elevator);

        // Κανείς δεν απαντά: περιμένει, μέχρι να απαντήσει κάποιος.
        service.statusMissing(1);
        CentralCostRestServer.RequestRecord waiting = service.newRequest(0, 2);
        assertEquals("WAITING", waiting.status);

        service.statusReceived(0, new StatusPoller.Status(0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE, List.of()));
        assertEquals("A", waiting.elevator);
    }

    @Test
    void shouldUseTheStopsFromStatusWhenChoosing() {

        // Ο A είναι στο ισόγειο αλλά ανεβαίνει στον 2ο, ο B ελεύθερος στον 1ο.
        service.statusReceived(0, new StatusPoller.Status(0,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING, List.of(2)));
        service.statusReceived(1, new StatusPoller.Status(1,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE, List.of()));

        assertEquals("B", service.newRequest(0, 2).elevator);
    }

    @Test
    void shouldIgnoreFailureOfAssignmentFromBeforeReset() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        service = new CentralCostRestServer.RequestService(2, 3, dispatcher);
        service.newRequest(0, 2);
        Dispatcher.Assignment old = dispatcher.sent.get(0);

        service.reset();
        service.newRequest(0, 2);
        service.dispatchFailed(old);

        assertEquals(1, ElevatorAvailability.getPeople(0));
    }

    // -------------------- elevators and reset --------------------

    @Test
    void shouldShowReservedSeatsInElevators() {

        service.newRequest(0, 2);
        service.newRequest(0, 2);

        assertEquals("[{\"id\": \"A\", \"floor\": 0, \"direction\": \"IDLE\", \"status\": \"IDLE\","
                        + " \"passengers\": 1, \"capacity\": 12, \"free\": 11},"
                        + " {\"id\": \"B\", \"floor\": 0, \"direction\": \"IDLE\", \"status\": \"IDLE\","
                        + " \"passengers\": 1, \"capacity\": 12, \"free\": 11}]",
                service.elevatorsJson());
    }

    @Test
    void shouldStartAgainAfterReset() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        service = new CentralCostRestServer.RequestService(2, 3, dispatcher);
        fillBothElevators();
        service.newRequest(0, 2);
        service.handleEvent("A", "IDLE", null, 2);

        assertEquals(java.util.List.of(), service.reset());

        assertEquals(1, dispatcher.cleared);
        assertEquals(1, dispatcher.elevatorResets);
        assertEquals("[]", service.allRequestsJson());
        assertTrue(WaitingQueue.EmptyQueue());
        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertTrue(service.elevatorsJson().startsWith("[{\"id\": \"A\", \"floor\": 0,"));

        CentralCostRestServer.RequestRecord record = service.newRequest(0, 2);
        assertEquals(1, record.requestId);
        assertEquals("A", record.elevator);
    }

    @Test
    void shouldStartAgainEvenIfAnElevatorWasNotReset() {

        RecordingDispatcher dispatcher = new RecordingDispatcher();
        dispatcher.notReset = java.util.List.of("B");
        service = new CentralCostRestServer.RequestService(2, 3, dispatcher);
        service.newRequest(0, 2);

        assertEquals(java.util.List.of("B"), service.reset());

        assertEquals("[]", service.allRequestsJson());
        assertEquals(1, service.newRequest(0, 2).requestId);
    }

    // Κρατά τις αναθέσεις αντί να τις στέλνει.
    private static final class RecordingDispatcher implements Dispatcher {
        final java.util.List<Assignment> sent = new java.util.ArrayList<>();
        int cleared;

        @Override
        public void dispatch(Assignment assignment) {
            sent.add(assignment);
        }

        @Override
        public void clear() {
            cleared++;
        }

        // Οι ανελκυστήρες που «δεν απαντούν» στο reset.
        java.util.List<String> notReset = java.util.List.of();
        int elevatorResets;

        @Override
        public java.util.List<String> resetElevators() {
            elevatorResets++;
            return notReset;
        }
    }

    // -------------------- building size --------------------

    @Test
    void shouldServeTwentyElevatorsAndTwoHundredFloors() {

        service = new CentralCostRestServer.RequestService(20, 200);

        assertEquals(200, service.getFloorCount());
        assertNull(CentralCostRestServer.validateFloors(0, 199, 200));
        assertEquals("Floor 200 does not exist.",
                CentralCostRestServer.validateFloors(0, 200, 200));
        assertEquals("ASSIGNED", service.newRequest(0, 199).status);
    }

    @Test
    void shouldAssignLastElevatorWhenOthersAreFull() {

        service = new CentralCostRestServer.RequestService(20, 200);

        // 19 ανελκυστήρες (A-S) x 12 επιβάτες: γεμάτοι.
        for (int i = 0; i < 19; i++) {
            ElevatorAvailability.updatePeople(i, 12);
        }

        assertEquals("T", service.newRequest(0, 199).elevator);
    }

    @Test
    void shouldAcceptEventsForEveryConfiguredElevator() {

        service = new CentralCostRestServer.RequestService(20, 200);

        assertNull(service.handleEvent("T", "IDLE", null, 199));
        assertEquals("Unknown elevator.", service.handleEvent("U", "IDLE", null, 0));
    }

    @Test
    void shouldConfigureAvailabilityForTwentyElevators() {

        ElevatorAvailability.configure(20);

        assertTrue(ElevatorAvailability.getAvailability(19));
        assertThrows(IllegalArgumentException.class, () -> ElevatorAvailability.configure(1));
        assertThrows(IllegalArgumentException.class, () -> ElevatorAvailability.configure(21));
    }

    @Test
    void shouldSendTheBuildingInConfig() {

        assertEquals("{\"floors\": 200, \"elevators\": 20, \"minFloors\": 3, \"maxFloors\": 200,"
                        + " \"minElevators\": 2, \"maxElevators\": 20}",
                CentralCostRestServer.configJson(200, 20));
    }

    // -------------------- options --------------------

    @Test
    void shouldUseDefaultOptions() {

        CentralCostRestServer.Options options = CentralCostRestServer.Options.parse(new String[0]);

        assertEquals(3, options.floors);
        assertEquals(2, options.elevators);
        assertEquals(8080, options.port);
        assertEquals("localhost", options.elevatorHost);
        assertEquals(8081, options.elevatorPort);
    }

    @Test
    void shouldReadGivenOptions() {

        CentralCostRestServer.Options options = CentralCostRestServer.Options.parse(
                new String[] {"--floors", "200", "--elevators", "20", "--port", "9080",
                        "--elevator-host", "10.0.0.5", "--elevator-port", "9001"});

        assertEquals(200, options.floors);
        assertEquals(20, options.elevators);
        assertEquals(9080, options.port);
        assertEquals("10.0.0.5", options.elevatorHost);
        assertEquals(9001, options.elevatorPort);
    }

    @Test
    void shouldRejectElevatorPortsThatDoNotFit() {

        assertEquals("--elevator-port 65530 leaves no port for elevator J.",
                optionError("--elevators", "10", "--elevator-port", "65530"));
        assertEquals("--port 8082 is the port of elevator B.", optionError("--port", "8082"));
        assertEquals("--elevator-host expects a host name such as localhost.",
                optionError("--elevator-host", "http://x"));
    }

    @Test
    void shouldRejectOptionsOutsideLimits() {

        assertEquals("--floors must be between 3 and 200, got 2.", optionError("--floors", "2"));
        assertEquals("--elevators must be between 2 and 20, got 21.", optionError("--elevators", "21"));
        assertEquals("--port must be between 1 and 65535, got 0.", optionError("--port", "0"));
    }

    @Test
    void shouldRejectUnknownOrIncompleteOptions() {

        assertEquals("Unknown argument: --speed", optionError("--speed", "3"));
        assertEquals("Missing value after --floors.", optionError("--floors"));
        assertEquals("--floors expects a whole number, got \"abc\".", optionError("--floors", "abc"));
    }

    private static String optionError(String... args) {
        return assertThrows(IllegalArgumentException.class,
                () -> CentralCostRestServer.Options.parse(args)).getMessage();
    }
}
