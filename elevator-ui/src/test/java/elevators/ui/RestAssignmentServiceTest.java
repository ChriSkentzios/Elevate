package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.text.ParseException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * Checks the REST client against prepared answers of the central system:
 * a {@link FakeHttpTransport} stands in for the network.
 */
class RestAssignmentServiceTest {

  private static final String REQUESTS =
      "http://localhost:8080/requests";

  private static final String UNKNOWN_REQUEST =
      "The elevator system does not know this request.";

  private final BuildingConfiguration building =
      new BuildingConfiguration(0, 3);

  /** The network of each test; new for every test. */
  private final FakeHttpTransport transport = new FakeHttpTransport();

  private final RestAssignmentService service =
      new RestAssignmentService("localhost", 8080, transport);

  private AssignmentResult requestZeroToTwo()
          throws ElevatorRequestException {
    return service.requestElevator(AssignmentRequest.of(0, 2, building));
  }

  /**
   * Checks that a call fails as "service unavailable" and returns the
   * exception, so the test can look at its cause.
   */
  private static ServiceUnavailableException assertUnavailable(
      final Executable call) {
    return assertThrows(ServiceUnavailableException.class, call);
  }

  /**
   * Checks that a call is refused for a reason the user can act on: a
   * plain {@link ElevatorRequestException}, not a service failure.
   *
   * @return The message the user will see.
   */
  private static String assertRefused(final Executable call) {
    final ElevatorRequestException thrown =
        assertThrows(ElevatorRequestException.class, call);
    assertEquals(ElevatorRequestException.class, thrown.getClass());
    return thrown.getMessage();
  }

  // ---- Requesting an elevator ---------------------------------------

  @Test
  void requestIsPostedAsJsonWithBothFloors()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"A\"}");
    requestZeroToTwo();
    assertEquals(List.of("POST " + REQUESTS
        + " {\"startFloor\":0,\"destinationFloor\":2}"), transport.calls());
  }

  @Test
  void hostAndPortGiveTheAddressOfTheCentralSystem()
          throws ElevatorRequestException {
    final FakeHttpTransport central = new FakeHttpTransport().answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"WAITING\"}");
    new RestAssignmentService("central.example", 9090, central)
        .requestElevator(AssignmentRequest.of(1, 0, building));
    assertEquals(List.of("POST http://central.example:9090/requests "
        + "{\"startFloor\":1,\"destinationFloor\":0}"), central.calls());
  }

  @Test
  void assignedAnswerGivesCodeAndElevator()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"A\"}");
    final AssignmentResult result = requestZeroToTwo();
    assertEquals("R-000001", result.getRequestId());
    assertEquals(AssignmentStatus.ASSIGNED, result.getStatus());
    assertEquals(Optional.of("A"), result.getElevator());
  }

  @Test
  void waitingAnswerGivesCodeWithoutElevator()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000002\", \"status\": \"WAITING\", "
        + "\"elevator\": null}");
    final AssignmentResult result = requestZeroToTwo();
    assertEquals("R-000002", result.getRequestId());
    assertEquals(AssignmentStatus.WAITING, result.getStatus());
    assertEquals(Optional.empty(), result.getElevator());
  }

  @Test
  void waitingAnswerWithoutElevatorFieldIsAccepted()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000002\", \"status\": \"WAITING\"}");
    assertEquals(AssignmentStatus.WAITING, requestZeroToTwo().getStatus());
  }

  @Test
  void unknownFieldsInAnAnswerAreIgnored()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"B\", \"etaSeconds\": 12, \"express\": false}");
    assertEquals(Optional.of("B"), requestZeroToTwo().getElevator());
  }

  @Test
  void badRequestAnswerIsRefusedWithTheCentralSystemsMessage() {
    transport.answer(400, "{\"error\": \"Floor 2 is closed.\"}");
    assertEquals("Floor 2 is closed.", assertRefused(this::requestZeroToTwo));
  }

  @Test
  void badRequestAnswerWithoutMessageIsRefusedWithGeneralMessage() {
    transport.answer(400, "Bad Request");
    assertEquals("The elevator system refused this request.",
        assertRefused(this::requestZeroToTwo));
  }

  @Test
  void notFoundAnswerToRequestMeansServiceUnavailable() {
    // 404 here means the address has no requests resource: a wrong port
    // or an unfinished server, not something the user can act on.
    transport.answer(404, "");
    assertUnavailable(this::requestZeroToTwo);
  }

  @Test
  void serverErrorMeansServiceUnavailable() {
    transport.answer(500, "{\"error\": \"Database down.\"}");
    final ServiceUnavailableException thrown =
        assertUnavailable(this::requestZeroToTwo);
    assertTrue(thrown.getMessage().contains("500"), thrown.getMessage());
  }

  @Test
  void fullQueueMeansServiceBusyWithMessageForTheUser() {
    transport.answer(503, "{\"error\": \"The waiting queue is full.\"}");
    final ServiceBusyException thrown =
        assertThrows(ServiceBusyException.class, this::requestZeroToTwo);
    assertEquals("The elevator system is busy right now."
        + " Please try again in a moment.", thrown.getMessage());
  }

  @Test
  void timeoutMeansServiceUnavailableWithTheTimeoutAsCause() {
    final HttpTimeoutException timeout =
        new HttpTimeoutException("request timed out");
    transport.fail(timeout);
    assertEquals(timeout, assertUnavailable(this::requestZeroToTwo).getCause());
  }

  @Test
  void refusedConnectionMeansServiceUnavailable() {
    transport.fail(new ConnectException("Connection refused"));
    assertInstanceOf(ConnectException.class,
        assertUnavailable(this::requestZeroToTwo).getCause());
  }

  @Test
  void malformedJsonMeansServiceUnavailable() {
    transport.answer(200, "{\"requestId\": \"R-000001\", \"status\": ");
    assertInstanceOf(ParseException.class,
        assertUnavailable(this::requestZeroToTwo).getCause());
  }

  @Test
  void assignedAnswerWithoutElevatorMeansServiceUnavailable() {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\"}");
    assertUnavailable(this::requestZeroToTwo);
  }

  @Test
  void assignedAnswerWithNullElevatorMeansServiceUnavailable() {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": null}");
    assertUnavailable(this::requestZeroToTwo);
  }

  @Test
  void assignedAnswerWithBlankElevatorMeansServiceUnavailable() {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \" \"}");
    assertUnavailable(this::requestZeroToTwo);
  }

  @Test
  void unknownStatusMeansServiceUnavailable() {
    transport.answer(200,
        "{\"requestId\": \"R-000001\", \"status\": \"PENDING\"}");
    assertUnavailable(this::requestZeroToTwo);
  }

  @Test
  void answerWithoutRequestCodeMeansServiceUnavailable() {
    transport.answer(200, "{\"status\": \"ASSIGNED\", \"elevator\": \"A\"}");
    assertUnavailable(this::requestZeroToTwo);
  }

  @Test
  void numericRequestCodeIsReadAsText() throws ElevatorRequestException {
    // The central system's server numbers its requests 1, 2, 3, ...
    transport.answer(200,
        "{\"requestId\": 1, \"status\": \"ASSIGNED\", \"elevator\": \"A\"}");
    final AssignmentResult result = requestZeroToTwo();
    assertEquals("1", result.getRequestId());
    assertEquals(Optional.of("A"), result.getElevator());
  }

  @Test
  void requestCodeZeroIsAccepted() throws ElevatorRequestException {
    transport.answer(200, "{\"requestId\": 0, \"status\": \"WAITING\"}");
    assertEquals("0", requestZeroToTwo().getRequestId());
  }

  @Test
  void invalidRequestCodesMeanServiceUnavailable() {
    // Neither text nor a non-negative integer written with plain digits.
    for (final String code : new String[] {
        "1.5", "1.0", "-1", "1e3", "true", "null", "\"\""}) {
      transport.answer(200, "{\"requestId\": " + code
          + ", \"status\": \"ASSIGNED\", \"elevator\": \"A\"}");
      assertInstanceOf(ParseException.class,
          assertUnavailable(this::requestZeroToTwo).getCause(), code);
    }
  }

  @Test
  void interruptedCallMeansServiceUnavailableAndKeepsTheInterrupt() {
    transport.interrupt();
    assertUnavailable(this::requestZeroToTwo);
    // Thread.interrupted() also clears the flag, for the next tests.
    assertTrue(Thread.interrupted());
  }

  @Test
  void nullRequestIsRejectedWithoutCallingTheCentralSystem() {
    assertEquals("No request was provided.",
        assertRefused(() -> service.requestElevator(null)));
    assertEquals(List.of(), transport.calls());
  }

  // ---- Checking the status of a request -----------------------------

  @Test
  void statusIsAskedWithTheRequestCodeInThePath()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000002\", \"status\": \"WAITING\"}");
    service.checkStatus("R-000002");
    assertEquals(List.of("GET " + REQUESTS + "/R-000002"), transport.calls());
  }

  @Test
  void statusAnswerAssignedGivesTheElevator()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000002\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"C\"}");
    final AssignmentResult result = service.checkStatus("R-000002");
    assertTrue(result.isAssigned());
    assertEquals(Optional.of("C"), result.getElevator());
  }

  @Test
  void statusAnswerWaitingKeepsTheRequestWaiting()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R-000002\", \"status\": \"WAITING\", "
        + "\"elevator\": null}");
    assertFalse(service.checkStatus("R-000002").isAssigned());
  }

  @Test
  void notFoundStatusAnswerIsRefusedAsUnknownRequest() {
    transport.answer(404, "");
    assertEquals(UNKNOWN_REQUEST,
        assertRefused(() -> service.checkStatus("R-999999")));
  }

  @Test
  void serverErrorOnStatusCheckMeansServiceUnavailable() {
    transport.answer(503, "");
    assertUnavailable(() -> service.checkStatus("R-000002"));
  }

  @Test
  void timeoutOnStatusCheckMeansServiceUnavailable() {
    transport.fail(new HttpTimeoutException("request timed out"));
    assertUnavailable(() -> service.checkStatus("R-000002"));
  }

  @Test
  void malformedStatusAnswerMeansServiceUnavailable() {
    transport.answer(200, "<html>Not Found</html>");
    assertUnavailable(() -> service.checkStatus("R-000002"));
  }

  @Test
  void statusAnswerAboutAnotherRequestMeansServiceUnavailable() {
    transport.answer(200,
        "{\"requestId\": \"R-000007\", \"status\": \"ASSIGNED\", "
        + "\"elevator\": \"A\"}");
    assertUnavailable(() -> service.checkStatus("R-000002"));
  }

  @Test
  void statusOfNumericRequestCodeIsAskedAndAccepted()
          throws ElevatorRequestException {
    transport
        .answer(200, "{\"requestId\": 1, \"status\": \"WAITING\"}")
        .answer(200, "{\"requestId\": 1, \"status\": \"ASSIGNED\", "
            + "\"elevator\": \"B\"}");
    final String code = requestZeroToTwo().getRequestId();
    final AssignmentResult result = service.checkStatus(code);
    assertEquals(List.of("POST " + REQUESTS
        + " {\"startFloor\":0,\"destinationFloor\":2}",
        "GET " + REQUESTS + "/1"), transport.calls());
    assertEquals("1", result.getRequestId());
    assertEquals(Optional.of("B"), result.getElevator());
  }

  @Test
  void numericStatusAnswerAboutAnotherRequestMeansServiceUnavailable() {
    transport.answer(200,
        "{\"requestId\": 7, \"status\": \"ASSIGNED\", \"elevator\": \"A\"}");
    assertUnavailable(() -> service.checkStatus("1"));
  }

  @Test
  void requestCodeIsPercentEncodedInThePath()
          throws ElevatorRequestException {
    transport.answer(200,
        "{\"requestId\": \"R 1/é\", \"status\": \"WAITING\"}");
    service.checkStatus("R 1/é");
    assertEquals(List.of("GET " + REQUESTS + "/R%201%2F%C3%A9"),
        transport.calls());
  }

  @Test
  void blankRequestCodeIsRefusedWithoutCallingTheCentralSystem() {
    assertEquals(UNKNOWN_REQUEST,
        assertRefused(() -> service.checkStatus(" ")));
    assertEquals(UNKNOWN_REQUEST,
        assertRefused(() -> service.checkStatus(null)));
    assertEquals(List.of(), transport.calls());
  }

  // ---- The address of the central system ----------------------------

  @Test
  void ipAddressesAreAcceptedAsHost() throws ElevatorRequestException {
    final FakeHttpTransport central = new FakeHttpTransport()
        .answer(200, "{\"requestId\": \"R-1\", \"status\": \"WAITING\"}")
        .answer(200, "{\"requestId\": \"R-1\", \"status\": \"WAITING\"}");
    new RestAssignmentService("127.0.0.1", 8080, central).checkStatus("R-1");
    new RestAssignmentService("::1", 8080, central).checkStatus("R-1");
    assertEquals(List.of("GET http://127.0.0.1:8080/requests/R-1",
        "GET http://[::1]:8080/requests/R-1"), central.calls());
  }

  @Test
  void malformedHostIsRejected() {
    for (final String host : new String[] {
        "a/b", "a?b", "a#b", "user@a", "a b", "a_b", "1:2", "", null}) {
      assertThrows(IllegalArgumentException.class,
          () -> new RestAssignmentService(host, 8080, transport), host);
    }
  }

  @Test
  void rejectedHostIsNamedInTheMessage() {
    final IllegalArgumentException thrown = assertThrows(
        IllegalArgumentException.class,
        () -> new RestAssignmentService("a/b", 8080, transport));
    assertEquals("Not a valid host: \"a/b\".", thrown.getMessage());
  }

  @Test
  void portOutsideLimitsIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> new RestAssignmentService("localhost", 0, transport));
    assertThrows(IllegalArgumentException.class,
        () -> new RestAssignmentService("localhost", 65536, transport));
  }
}
