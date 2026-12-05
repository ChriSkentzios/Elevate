package central;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

        assertNull(service.handleEvent("A", "DROPPED_OFF"));

        assertEquals("ASSIGNED", service.get(waiting.requestId).status);
        assertEquals("A", service.get(waiting.requestId).elevator);
    }

    @Test
    void shouldServeWaitingRequestsInOrder() {

        fillBothElevators();
        CentralCostRestServer.RequestRecord first = service.newRequest(0, 2);
        CentralCostRestServer.RequestRecord second = service.newRequest(1, 2);

        service.handleEvent("B", "DROPPED_OFF");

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
            assertNull(service.handleEvent(record.elevator, "DROPPED_OFF"));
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

        service.handleEvent("A", "DROPPED_OFF");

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

        assertNull(service.handleEvent("A", "PICKED_UP"));
        assertNull(service.handleEvent("B", "IDLE"));
    }

    @Test
    void shouldRejectUnknownElevator() {

        assertEquals("Unknown elevator.", service.handleEvent("C", "DROPPED_OFF"));
        assertEquals("Unknown elevator.", service.handleEvent("AB", "DROPPED_OFF"));
        assertEquals("Unknown elevator.", service.handleEvent(null, "DROPPED_OFF"));
    }

    @Test
    void shouldRejectUnknownEvent() {

        assertEquals("Unknown event.", service.handleEvent("A", "FLY"));
        assertEquals("Unknown event.", service.handleEvent("A", null));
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
        for (int i = 0; i < 19 * 12; i++) {
            service.newRequest(0, 199);
        }

        assertEquals("T", service.newRequest(0, 199).elevator);
    }

    @Test
    void shouldAcceptEventsForEveryConfiguredElevator() {

        service = new CentralCostRestServer.RequestService(20, 200);

        assertNull(service.handleEvent("T", "IDLE"));
        assertEquals("Unknown elevator.", service.handleEvent("U", "IDLE"));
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
    }

    @Test
    void shouldReadGivenOptions() {

        CentralCostRestServer.Options options = CentralCostRestServer.Options.parse(
                new String[] {"--floors", "200", "--elevators", "20", "--port", "8090"});

        assertEquals(200, options.floors);
        assertEquals(20, options.elevators);
        assertEquals(8090, options.port);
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
