package evaluation.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import evaluation.client.CentralClient.BuildingConfig;
import evaluation.client.CentralClient.RequestState;
import evaluation.client.CentralClient.SubmitResult;
import java.net.ConnectException;
import java.util.List;
import org.junit.jupiter.api.Test;

class HttpCentralClientTest {

  private final FakeHttpTransport transport = new FakeHttpTransport();

  private final HttpCentralClient client =
      new HttpCentralClient("http://localhost:8080/", transport);

  @Test
  void readsTheBuilding() throws Exception {
    transport.answer(200, "{\"floors\": 10, \"elevators\": 3, "
        + "\"minFloors\": 3, \"maxFloors\": 200, \"minElevators\": 2, "
        + "\"maxElevators\": 20}");

    assertEquals(new BuildingConfig(10, 3), client.config());
    assertEquals(List.of("GET http://localhost:8080/config"),
        transport.calls());
  }

  @Test
  void configWithoutFloorsIsAnError() {
    transport.answer(200, "{\"elevators\": 3}");

    final CentralException e =
        assertThrows(CentralException.class, client::config);
    assertEquals("GET /config answered without a whole number floors",
        e.getMessage());
  }

  @Test
  void resetSucceeds() throws Exception {
    transport.answer(200, "{\"status\": \"RESET_SUCCESS\"}");

    client.reset();

    assertEquals(List.of("POST http://localhost:8080/reset {}"),
        transport.calls());
  }

  @Test
  void resetOfAnElevatorFails() {
    transport.answer(503, "{\"error\": \"Elevators not reset: B\"}");

    final CentralException e =
        assertThrows(CentralException.class, client::reset);
    assertEquals("POST /reset answered 503: Elevators not reset: B",
        e.getMessage());
  }

  @Test
  void centralSystemDoesNotAnswer() {
    transport.fail(new ConnectException("Connection refused"));

    final CentralException e =
        assertThrows(CentralException.class, client::reset);
    assertTrue(e.getMessage().startsWith(
        "The central system at http://localhost:8080 did not answer "
        + "POST /reset"), e.getMessage());
  }

  @Test
  void submitAssigned() throws Exception {
    transport.answer(200,
        "{\"requestId\": \"1\", \"status\": \"ASSIGNED\", \"elevator\": \"A\"}");

    final SubmitResult result = client.submit(0, 7);

    assertEquals(new SubmitResult(200, "1", true, "A", null), result);
    assertEquals(List.of("POST http://localhost:8080/requests "
        + "{\"startFloor\": 0, \"destinationFloor\": 7}"), transport.calls());
  }

  @Test
  void submitWaiting() throws Exception {
    transport.answer(200,
        "{\"requestId\": \"2\", \"status\": \"WAITING\", \"elevator\": null}");

    assertEquals(new SubmitResult(200, "2", false, null, null),
        client.submit(3, 0));
  }

  @Test
  void submitRejected() throws Exception {
    transport.answer(503, "{\"error\": \"The waiting queue is full.\"}")
        .answer(400, "{\"error\": \"Floor 9 does not exist.\"}")
        .answer(500, "oops");

    assertEquals(SubmitResult.rejected(503, "The waiting queue is full."),
        client.submit(0, 1));
    assertEquals(SubmitResult.rejected(400, "Floor 9 does not exist."),
        client.submit(0, 9));
    assertEquals(SubmitResult.rejected(500, "oops"), client.submit(0, 1));
  }

  @Test
  void submitWithoutAnswer() throws Exception {
    transport.fail(new ConnectException("Connection refused"));

    final SubmitResult result = client.submit(0, 1);

    assertEquals(0, result.httpStatus());
    assertNull(result.requestId());
    assertTrue(result.error().contains("Connection refused"));
  }

  @Test
  void submitWithBrokenAnswerCannotBeFollowed() throws Exception {
    transport.answer(200, "{\"status\": \"ASSIGNED\"}");

    final SubmitResult result = client.submit(0, 1);

    assertEquals(0, result.httpStatus());
    assertEquals("POST /requests answered without a requestId",
        result.error());
  }

  @Test
  void readsAllRequests() throws Exception {
    transport.answer(200, "[{\"requestId\": \"1\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"B\"}, {\"requestId\": \"2\", "
        + "\"status\": \"WAITING\", \"elevator\": null}]");

    final List<RequestState> states = client.requests();

    assertEquals(List.of(new RequestState("1", true, "B"),
        new RequestState("2", false, null)), states);
    assertEquals(List.of("GET http://localhost:8080/requests"),
        transport.calls());
  }

  @Test
  void readsNoRequests() throws Exception {
    transport.answer(200, "[]");

    assertTrue(client.requests().isEmpty());
  }

  @Test
  void unknownStatusIsAnError() {
    transport.answer(200,
        "[{\"requestId\": \"1\", \"status\": \"LOST\", \"elevator\": null}]");

    final CentralException e =
        assertThrows(CentralException.class, client::requests);
    assertEquals("GET /requests answered an unknown status: LOST",
        e.getMessage());
  }

  @Test
  void brokenArrayIsAnError() {
    transport.answer(200, "[{\"requestId\": \"1\"");

    assertThrows(CentralException.class, client::requests);
  }

  @Test
  void addressMustBeHttpWithHost() {
    assertEquals("http://host:9000",
        HttpCentralClient.checkedBaseUrl(" http://host:9000/ "));
    assertThrows(IllegalArgumentException.class,
        () -> HttpCentralClient.checkedBaseUrl("localhost:8080"));
    assertThrows(IllegalArgumentException.class,
        () -> HttpCentralClient.checkedBaseUrl("ftp://host"));
    assertThrows(IllegalArgumentException.class,
        () -> HttpCentralClient.checkedBaseUrl("http://"));
    assertThrows(IllegalArgumentException.class,
        () -> HttpCentralClient.checkedBaseUrl(null));
    assertFalse(HttpCentralClient.DEFAULT_BASE_URL.endsWith("/"));
  }
}
