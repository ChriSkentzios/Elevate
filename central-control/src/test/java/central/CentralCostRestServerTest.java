package central;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CentralCostRestServerTest {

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

        assertNull(CentralCostRestServer.validateFloors(0, 2));
    }

    @Test
    void shouldRejectMissingStartFloor() {

        assertEquals("startFloor is missing or is not a whole number.",
                CentralCostRestServer.validateFloors(null, 2));
    }

    @Test
    void shouldRejectMissingDestinationFloor() {

        assertEquals("destinationFloor is missing or is not a whole number.",
                CentralCostRestServer.validateFloors(0, null));
    }

    @Test
    void shouldRejectNegativeFloor() {

        assertEquals("Floor -1 does not exist.",
                CentralCostRestServer.validateFloors(-1, 2));
        assertEquals("Floor -3 does not exist.",
                CentralCostRestServer.validateFloors(0, -3));
    }

    @Test
    void shouldRejectSameStartAndDestination() {

        assertEquals("Start floor and destination floor must differ.",
                CentralCostRestServer.validateFloors(2, 2));
    }
}
