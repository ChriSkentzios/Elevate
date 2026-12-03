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
}
