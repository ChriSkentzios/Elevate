package evaluation.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import evaluation.client.HttpTransport;
import evaluation.client.JdkHttpTransport;
import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import org.junit.jupiter.api.Test;

class EventServerTest {

  private final EventLog log = new EventLog();

  private EventServer.Reply post(final String body) {
    return EventServer.handle("POST", "/events", body, log);
  }

  private void assertError(final EventServer.Reply reply, final int status,
                           final String message) {
    assertEquals(status, reply.status());
    assertEquals("{\"error\": \"" + message + "\"}", reply.body());
  }

  @Test
  void pickedUpIsKept() {
    final EventServer.Reply reply = post("{\"elevator\": \"A\", "
        + "\"event\": \"PICKED_UP\", \"requestId\": \"1\", \"floor\": 0, "
        + "\"timeMs\": 1733140000123}");

    assertEquals(200, reply.status());
    assertEquals("", reply.body());
    assertEquals(new ElevatorEventRecord("A", Type.PICKED_UP, "1", 0,
        1733140000123L), log.find("1", Type.PICKED_UP));
  }

  @Test
  void droppedOffIsKept() {
    assertEquals(200, post("{\"elevator\": \"B\", \"event\": \"DROPPED_OFF\","
        + " \"requestId\": \"12\", \"floor\": 7, \"timeMs\": 5}").status());

    assertEquals(7, log.find("12", Type.DROPPED_OFF).floor());
  }

  @Test
  void idleWithNullRequestIdIsKept() {
    assertEquals(200, post("{\"elevator\": \"A\", \"event\": \"IDLE\", "
        + "\"requestId\": null, \"floor\": 2, \"timeMs\": 5}").status());

    assertEquals(1, log.idleCount());
  }

  @Test
  void brokenJsonIsRejected() {
    final EventServer.Reply reply = post("{\"elevator\": \"A\",");

    assertEquals(400, reply.status());
    assertEquals("{\"error\": \"Invalid JSON: Expected '\\\"' "
        + "at position 17.\"}", reply.body());
  }

  @Test
  void unknownEventIsRejected() {
    assertError(post("{\"elevator\": \"A\", \"event\": \"ARRIVED\", "
        + "\"requestId\": \"1\", \"floor\": 0, \"timeMs\": 5}"),
        400, "Unknown event: ARRIVED");
    assertError(post("{\"elevator\": \"A\", \"event\": \"picked_up\", "
        + "\"requestId\": \"1\", \"floor\": 0, \"timeMs\": 5}"),
        400, "Unknown event: picked_up");
    assertNull(log.find("1", Type.PICKED_UP));
  }

  @Test
  void missingOrWrongFieldsAreRejected() {
    assertError(post("{\"event\": \"IDLE\", \"floor\": 0, \"timeMs\": 5}"),
        400, "Missing field: elevator");
    assertError(post("{\"elevator\": \"A\", \"floor\": 0, \"timeMs\": 5}"),
        400, "Missing field: event");
    assertError(post("{\"elevator\": \"A\", \"event\": \"PICKED_UP\", "
        + "\"requestId\": null, \"floor\": 0, \"timeMs\": 5}"),
        400, "Missing field: requestId (needed for PICKED_UP)");
    assertError(post("{\"elevator\": \"A\", \"event\": \"DROPPED_OFF\", "
        + "\"requestId\": 1, \"floor\": 0, \"timeMs\": 5}"),
        400, "requestId must be text");
    assertError(post("{\"elevator\": \"A\", \"event\": \"IDLE\", "
        + "\"timeMs\": 5}"), 400, "Missing field: floor");
    assertError(post("{\"elevator\": \"A\", \"event\": \"IDLE\", "
        + "\"floor\": -1, \"timeMs\": 5}"),
        400, "floor must be a whole number of at least 0");
    assertError(post("{\"elevator\": \"A\", \"event\": \"IDLE\", "
        + "\"floor\": 1, \"timeMs\": 2.5}"),
        400, "timeMs must be a whole number of at least 0");
  }

  @Test
  void otherMethodsAndPathsAreRejected() {
    assertError(EventServer.handle("GET", "/events", "", log),
        405, "Use POST /events.");
    assertError(EventServer.handle("POST", "/events/1", "{}", log),
        404, "Unknown path: /events/1");
  }

  @Test
  void tooLargeBodyIsRejected() {
    final String body = "x".repeat(EventServer.MAX_BODY_BYTES + 1);

    assertError(post(body), 400, "The body is too large.");
  }

  /** One real round trip, on a free port of this computer. */
  @Test
  void serverAnswersOverHttp() throws Exception {
    final EventServer server = EventServer.start(
        new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), log);
    try {
      final HttpTransport http = new JdkHttpTransport();
      final URI events =
          URI.create("http://127.0.0.1:" + server.port() + "/events");

      final HttpTransport.Reply ok = http.post(events, "{\"elevator\": "
          + "\"A\", \"event\": \"PICKED_UP\", \"requestId\": \"1\", "
          + "\"floor\": 0, \"timeMs\": 42}");
      final HttpTransport.Reply bad = http.post(events, "not json");

      assertEquals(200, ok.statusCode());
      assertEquals("", ok.body());
      assertEquals(42, log.find("1", Type.PICKED_UP).timeMs());
      assertEquals(400, bad.statusCode());
    } finally {
      server.stop();
    }
  }
}
