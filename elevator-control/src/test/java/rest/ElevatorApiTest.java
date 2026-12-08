package rest;

import control.ElevatorRoute;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElevatorApiTest {

    private ElevatorApi api;

    // Πόσες φορές κλήθηκε η επιπλέον ενέργεια του reset.
    private int resets;

    @BeforeEach
    void setUp() {
        // Ένα πρόγραμμα για τον ανελκυστήρα C, όροφοι 0-9.
        ElevatorRoute.configureSingle("C", 0, 9, 12);
        api = new ElevatorApi("C", () -> resets++);
    }

    private static ElevatorRestServer.AssignmentRequest request(
            String elevator, String requestId,
            Integer originFloor, Integer destinationFloor) {

        ElevatorRestServer.AssignmentRequest request =
                new ElevatorRestServer.AssignmentRequest();
        request.elevator = elevator;
        request.requestId = requestId;
        request.originFloor = originFloor;
        request.destinationFloor = destinationFloor;
        return request;
    }

    private static void assertError(String message,
                                    ElevatorApi.Response response) {
        assertEquals(400, response.status());
        assertEquals(Map.of("error", message), response.body());
    }

    @Test
    void testStatusWithoutLetterShowsOwnElevator() {
        ElevatorApi.Response response = api.status(null);

        assertEquals(200, response.status());
        assertEquals("C", response.body().get("elevator"));
        assertEquals("IDLE", response.body().get("state"));
        assertEquals(0, response.body().get("floor"));
        assertEquals("NONE", response.body().get("direction"));
        assertEquals("CLOSED", response.body().get("doors"));
        assertEquals(0, response.body().get("load"));
        assertEquals(12, response.body().get("capacity"));
        assertEquals(List.of(), response.body().get("onboard"));
        assertEquals(List.of(), response.body().get("stops"));
        assertTrue(response.body().containsKey("timestamp"));
    }

    @Test
    void testStatusWithOwnLetterInAnyCase() {
        assertEquals(200, api.status(" c ").status());
    }

    @Test
    void testStatusOfAnotherElevatorIsRefused() {
        assertError("Unknown elevator: A", api.status("A"));
    }

    @Test
    void testAssignmentAddsPickUpAndDropOffStops() {
        ElevatorApi.Response response =
                api.assign(request("C", "7", 5, 8));

        assertEquals(202, response.status());
        assertEquals(Map.of("requestId", "7"), response.body());

        List<?> stops = (List<?>) api.status(null).body().get("stops");
        assertTrue(stops.contains(Map.of(
                "floor", 5, "pickUp", List.of("7"), "dropOff", List.of())));
        assertTrue(stops.contains(Map.of(
                "floor", 8, "pickUp", List.of(), "dropOff", List.of("7"))));
    }

    @Test
    void testAssignmentAcceptsLowercaseLetter() {
        assertEquals(202, api.assign(request("c", "8", 6, 9)).status());
    }

    @Test
    void testAssignmentWithMissingFieldIsRefused() {
        assertError("Missing required assignment fields",
                api.assign(request("C", "9", null, 2)));
        assertError("Missing required assignment fields",
                api.assign(request("C", " ", 1, 2)));
        assertError("Missing required assignment fields", api.assign(null));
    }

    @Test
    void testAssignmentToAnotherElevatorIsRefused() {
        assertError("Unknown elevator: B",
                api.assign(request("B", "10", 1, 2)));
    }

    @Test
    void testAssignmentOutsideFloorsIsRefused() {
        assertError("Floor is outside elevator limits",
                api.assign(request("C", "11", 1, 10)));
    }

    @Test
    void testAssignmentWithSameFloorsIsRefused() {
        assertError("Start and destination floors must be different",
                api.assign(request("C", "12", 4, 4)));
    }

    @Test
    void testResetForgetsOldRequests() {
        api.assign(request("C", "1", 5, 8));

        ElevatorApi.Response response = api.reset();

        assertEquals(200, response.status());
        assertEquals(Map.of("status", "RESET_SUCCESS"), response.body());
        assertEquals(1, resets);

        Map<String, Object> status = api.status(null).body();
        assertEquals(0, status.get("floor"));
        assertEquals(List.of(), status.get("onboard"));
        assertEquals(List.of(), status.get("stops"));

        // Το κεντρικό ξαναρχίζει από το 1 μετά το δικό του reset.
        assertEquals(202, api.assign(request("C", "1", 5, 8)).status());
        api.reset();
    }

    @Test
    void testSameRequestTwiceIsAccepted() {
        api.assign(request("C", "13", 6, 9));

        // Επανάληψη του κεντρικού: 202, χωρίς νέα στάση.
        ElevatorApi.Response response = api.assign(request("C", "13", 6, 9));

        assertEquals(202, response.status());
        assertEquals(Map.of("requestId", "13"), response.body());
        assertEquals(2, ((List<?>) api.status(null).body().get("stops")).size());
    }

    @Test
    void testSameIdWithOtherFloorsIsRefused() {
        api.assign(request("C", "14", 6, 9));

        assertError("Request already exists: 14",
                api.assign(request("C", "14", 6, 8)));
    }
}
