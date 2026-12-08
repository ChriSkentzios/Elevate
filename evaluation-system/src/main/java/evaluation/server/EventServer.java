package evaluation.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import evaluation.json.FlatJson;
import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Map;

/**
 * The evaluation system's REST server: it takes the elevators' events at
 * {@code POST /events} (section 6 of docs/rest-api.md) and keeps them in an
 * {@link EventLog}.
 *
 * <p>An elevator sends its events here when it is started with
 * {@code --evaluation http://localhost:8070}. The event has the same form
 * as the one the central system gets, so nothing changes in the elevator:
 *
 * <pre>
 * POST /events
 * {"elevator": "A", "event": "PICKED_UP", "requestId": "1", "floor": 0,
 *  "timeMs": 1733140000123}
 * </pre>
 *
 * <p>Answers: {@code 200} with an empty body when the event is taken;
 * {@code 400 {"error": "..."}} for broken JSON, an unknown event or a
 * missing or wrong field; {@code 405} for another method; {@code 404} for
 * another path. The server only stores the event and answers at once; the
 * times are computed at the end of the scenario.
 */
public final class EventServer {

  /** The port the evaluation system listens on unless told otherwise. */
  public static final int DEFAULT_PORT = 8070;

  /** The path of the events. */
  public static final String EVENTS_PATH = "/events";

  /** Bodies larger than this are rejected; an event is ~100 bytes. */
  static final int MAX_BODY_BYTES = 64 * 1024;

  private static final int OK = 200;

  private static final int BAD_REQUEST = 400;

  private static final int NOT_FOUND = 404;

  private static final int METHOD_NOT_ALLOWED = 405;

  /** No body in the answer, for sendResponseHeaders. */
  private static final int NO_BODY = -1;

  private final HttpServer server;

  private final EventLog log;

  private EventServer(final HttpServer httpServer, final EventLog eventLog) {
    this.server = httpServer;
    this.log = eventLog;
  }

  /**
   * Starts the server on all network interfaces.
   *
   * @param port The port; 0 picks any free one (for the tests).
   * @param log Where the events are kept.
   * @return The running server.
   * @throws IOException If the port cannot be used, e.g. it is taken.
   */
  public static EventServer start(final int port, final EventLog log)
      throws IOException {
    return start(new InetSocketAddress(port), log);
  }

  /**
   * Starts the server on the given address, e.g. only on this computer's
   * loopback address in the tests.
   *
   * @param address The address and port; port 0 picks any free one.
   * @param log Where the events are kept.
   * @return The running server.
   * @throws IOException If the address cannot be used.
   */
  public static EventServer start(final InetSocketAddress address,
                                  final EventLog log) throws IOException {
    final HttpServer httpServer = HttpServer.create(address, 0);
    final EventServer eventServer = new EventServer(httpServer, log);
    httpServer.createContext("/", eventServer::exchange);
    httpServer.start();
    return eventServer;
  }

  /**
   * The port the server listens on; useful when it was started on port 0.
   *
   * @return The port.
   */
  public int port() {
    return server.getAddress().getPort();
  }

  /** Stops the server at once. */
  public void stop() {
    server.stop(0);
  }

  private void exchange(final HttpExchange exchange) throws IOException {
    try (exchange) {
      final String body = readBody(exchange.getRequestBody());
      final Reply reply = handle(exchange.getRequestMethod(),
          exchange.getRequestURI().getPath(), body, log);
      if (reply.body().isEmpty()) {
        exchange.sendResponseHeaders(reply.status(), NO_BODY);
        return;
      }
      final byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type",
          "application/json; charset=utf-8");
      exchange.sendResponseHeaders(reply.status(), bytes.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(bytes);
      }
    }
  }

  /**
   * Reads at most one byte more than allowed, so that a body that is too
   * large is noticed without reading all of it.
   */
  private static String readBody(final InputStream in) throws IOException {
    final byte[] bytes = in.readNBytes(MAX_BODY_BYTES + 1);
    return new String(bytes, StandardCharsets.UTF_8);
  }

  /**
   * Answers one HTTP request. Everything the server decides happens here,
   * without a network, so that the tests can call it directly.
   *
   * @param method The HTTP method, e.g. POST.
   * @param path The path, e.g. /events.
   * @param body The request body.
   * @param log Where a valid event is kept.
   * @return The status code and body of the answer.
   */
  static Reply handle(final String method, final String path,
                      final String body, final EventLog log) {
    if (!EVENTS_PATH.equals(path)) {
      return error(NOT_FOUND, "Unknown path: " + path);
    }
    if (!"POST".equals(method)) {
      return error(METHOD_NOT_ALLOWED, "Use POST " + EVENTS_PATH + ".");
    }
    if (body.length() > MAX_BODY_BYTES) {
      return error(BAD_REQUEST, "The body is too large.");
    }
    final ElevatorEventRecord event;
    try {
      event = parse(body);
    } catch (final InvalidEventException e) {
      return error(BAD_REQUEST, e.getMessage());
    }
    log.add(event);
    return new Reply(OK, "");
  }

  /**
   * Reads an event in the form of the contract.
   *
   * @param body The JSON body.
   * @return The event.
   * @throws InvalidEventException If the JSON is broken, the event is
   *     unknown, or a field is missing or wrong; the message says which.
   */
  static ElevatorEventRecord parse(final String body)
      throws InvalidEventException {
    final Map<String, Object> json;
    try {
      json = FlatJson.parseObject(body);
    } catch (final ParseException e) {
      throw new InvalidEventException("Invalid JSON: " + e.getMessage());
    }

    final String elevator = text(json, "elevator");
    if (elevator == null || elevator.isBlank()) {
      throw new InvalidEventException("Missing field: elevator");
    }
    final String eventName = text(json, "event");
    if (eventName == null) {
      throw new InvalidEventException("Missing field: event");
    }
    final Type type = Type.fromName(eventName);
    if (type == null) {
      throw new InvalidEventException("Unknown event: " + eventName);
    }
    final String requestId = text(json, "requestId");
    if (type != Type.IDLE && (requestId == null || requestId.isBlank())) {
      throw new InvalidEventException(
          "Missing field: requestId (needed for " + type + ")");
    }
    final long floor = wholeNumber(json, "floor");
    if (floor > Integer.MAX_VALUE) {
      throw new InvalidEventException("floor is too large");
    }
    final long timeMs = wholeNumber(json, "timeMs");
    return new ElevatorEventRecord(elevator, type,
        (type == Type.IDLE) ? null : requestId, (int) floor, timeMs);
  }

  /** A text field; null if missing or null; an error if not text. */
  private static String text(final Map<String, Object> json,
                             final String name)
      throws InvalidEventException {
    final Object value = json.get(name);
    if (value == null || value instanceof String) {
      return (String) value;
    }
    throw new InvalidEventException(name + " must be text");
  }

  /** A required whole number of at least 0. */
  private static long wholeNumber(final Map<String, Object> json,
                                  final String name)
      throws InvalidEventException {
    final Object value = json.get(name);
    if (value == null) {
      throw new InvalidEventException("Missing field: " + name);
    }
    if (value instanceof BigDecimal number) {
      try {
        final long result = number.longValueExact();
        if (result >= 0) {
          return result;
        }
      } catch (final ArithmeticException e) {
        // Not whole, or too large: same message as below.
      }
    }
    throw new InvalidEventException(
        name + " must be a whole number of at least 0");
  }

  private static Reply error(final int status, final String message) {
    return new Reply(status, "{\"error\": " + FlatJson.quote(message) + "}");
  }

  /**
   * An answer of the server.
   *
   * @param status The HTTP status code.
   * @param body The body; empty for none.
   */
  record Reply(int status, String body) {
  }

  /** An event that cannot be taken; the message says why. */
  static final class InvalidEventException extends Exception {

    private static final long serialVersionUID = 1L;

    InvalidEventException(final String message) {
      super(message);
    }
  }
}
