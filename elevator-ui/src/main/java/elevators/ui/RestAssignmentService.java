package elevators.ui;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Gets elevator assignments from the central control system over its
 * REST interface.
 *
 * <p>A request is sent as {@code POST /requests} with the two floors,
 * {@code startFloor} and {@code destinationFloor}, and the status of a
 * waiting request is asked with {@code GET /requests/{id}}. Both answer
 * with the request code, its status and, once assigned, the elevator
 * letter. The request code may be text or a non-negative integer; an
 * integer is kept as its digits, so 1 becomes "1" for the rest of the
 * program. The paths and field names are those of the team's REST
 * interface and of the central system's draft server. Every value of this
 * contract is kept in the constants at the top of this class, so a change
 * to it is made in one place.
 *
 * <p>A failure of the central system, whatever it is, becomes a
 * {@link ServiceUnavailableException}: no connection, no answer within the
 * time limits of the transport, an unexpected status code such as 500, or
 * an answer that cannot be read. A refusal that the user can act on
 * becomes a plain {@link ElevatorRequestException}: the central system's
 * own message for 400 (or a general refusal message if it gives none),
 * and "unknown request" for 404 on a status check. A 503 answer means
 * that the central system works but its waiting queue is full, so it
 * becomes a {@link ServiceBusyException} that asks the user to try again
 * in a moment.
 *
 * <p>The HTTP calls go through an {@link HttpTransport}, so the unit tests
 * can give prepared answers without a network.
 */
public final class RestAssignmentService implements AssignmentService {

  // ---- The REST contract with the central system --------------------
  // The same as in the central system's server: change both together.

  /** Path of the requests; a request's status is one level below it. */
  private static final String REQUESTS_PATH = "/requests";

  /** In the request body: the floor the user is on. */
  private static final String FIELD_START_FLOOR = "startFloor";

  /** In the request body: the floor the user wants to reach. */
  private static final String FIELD_DESTINATION_FLOOR = "destinationFloor";

  /**
   * In an answer: the code of the request, as text or as a non-negative
   * integer. An integer is kept as its digits, e.g. 1 becomes "1".
   */
  private static final String FIELD_REQUEST_ID = "requestId";

  /** In an answer: {@link #STATUS_ASSIGNED} or {@link #STATUS_WAITING}. */
  private static final String FIELD_STATUS = "status";

  /** In an answer: the elevator letter; null or absent while waiting. */
  private static final String FIELD_ELEVATOR = "elevator";

  /** In a 400 answer: why the request was refused. */
  private static final String FIELD_ERROR = "error";

  private static final String STATUS_ASSIGNED = "ASSIGNED";

  private static final String STATUS_WAITING = "WAITING";

  /** The request was served; the body is a result. */
  private static final int HTTP_OK = 200;

  /** A new request was refused, e.g. for a floor that does not exist. */
  private static final int HTTP_BAD_REQUEST = 400;

  /** A status check named a request the central system does not know. */
  private static final int HTTP_NOT_FOUND = 404;

  /** The waiting queue is full: the request was not taken, try later. */
  private static final int HTTP_SERVICE_UNAVAILABLE = 503;

  // ---- End of the contract ------------------------------------------

  private static final String SCHEME = "http";

  private static final int MIN_PORT = 1;

  private static final int MAX_PORT = 65535;

  /**
   * The characters a host name or an IP address can have. Others, such as
   * '/', '?' or '@', would change the meaning of the address.
   */
  private static final Pattern HOST_CHARACTERS =
      Pattern.compile("[A-Za-z0-9.\\-:\\[\\]]+");

  /** Characters that need no percent-encoding in a URI path segment. */
  private static final Pattern UNRESERVED = Pattern.compile("[A-Za-z0-9._~-]");

  /** The same text as the simulated service uses. */
  private static final String UNKNOWN_REQUEST_MESSAGE =
      "The elevator system does not know this request.";

  /** The same text as the simulated service uses. */
  private static final String NO_REQUEST_MESSAGE = "No request was provided.";

  /** Shown for a 503 answer: the central system works but is full. */
  static final String BUSY_MESSAGE =
      "The elevator system is busy right now."
      + " Please try again in a moment.";

  /** Shown for a 400 answer that does not say why. */
  private static final String GENERAL_REFUSAL_MESSAGE =
      "The elevator system refused this request.";

  /** The address of the requests, e.g. http://localhost:8080/requests. */
  private final URI requestsUri;

  private final HttpTransport transport;

  /**
   * Creates the service for a central system at the given address. No
   * connection is made until the first request.
   *
   * @param host The host name or IP address of the central system.
   * @param port The port of the central system, 1 to 65535.
   * @param httpTransport What sends the HTTP requests.
   * @throws IllegalArgumentException If the host or port is not valid.
   */
  public RestAssignmentService(final String host, final int port,
                               final HttpTransport httpTransport) {
    this.requestsUri = requestsUri(host, port);
    this.transport = httpTransport;
  }

  /**
   * Sends a request for an elevator to the central system.
   *
   * @param request The validated origin and destination.
   * @return The request's code and either its elevator or the waiting
   *     status.
   * @throws ServiceUnavailableException If the central system cannot be
   *     reached, does not answer in time, fails or answers in a way that
   *     cannot be read.
   * @throws ServiceBusyException If the central system's waiting queue
   *     is full (HTTP 503).
   * @throws ElevatorRequestException If the central system refuses the
   *     request (with its own message, or a general one if it gives
   *     none), or no request is given.
   */
  @Override
  public AssignmentResult requestElevator(final AssignmentRequest request)
          throws ElevatorRequestException {
    if (request == null) {
      throw new ElevatorRequestException(NO_REQUEST_MESSAGE);
    }
    // The field names need no escaping and Java writes an int with ASCII
    // digits whatever the machine's language, so plain text is enough.
    final String body = "{\"" + FIELD_START_FLOOR + "\":"
        + request.getOriginFloor()
        + ",\"" + FIELD_DESTINATION_FLOOR + "\":"
        + request.getDestinationFloor() + "}";
    final HttpTransport.Reply reply =
        exchange(() -> transport.post(requestsUri, body));
    if (reply.statusCode() == HTTP_BAD_REQUEST) {
      throw new ElevatorRequestException(readRefusal(reply.body()));
    }
    if (reply.statusCode() == HTTP_SERVICE_UNAVAILABLE) {
      throw new ServiceBusyException(BUSY_MESSAGE);
    }
    if (reply.statusCode() != HTTP_OK) {
      throw unexpectedStatus(reply);
    }
    return readResult(reply.body());
  }

  /**
   * Asks the central system where a request stands.
   *
   * @param requestId The code returned by {@link #requestElevator}; for a
   *     numeric code, its digits, e.g. "1".
   * @return The request's current status and, once assigned, its
   *     elevator.
   * @throws ServiceUnavailableException If the central system cannot be
   *     reached, does not answer in time, fails or answers in a way that
   *     cannot be read, or about another request.
   * @throws ElevatorRequestException If the central system does not know
   *     the code, or no code is given.
   */
  @Override
  public AssignmentResult checkStatus(final String requestId)
          throws ElevatorRequestException {
    if (requestId == null || requestId.isBlank()) {
      throw new ElevatorRequestException(UNKNOWN_REQUEST_MESSAGE);
    }
    // The encoded code has only unreserved characters, so it is a valid
    // path segment and cannot reach another path.
    final URI statusUri =
        URI.create(requestsUri + "/" + encodePathSegment(requestId));
    final HttpTransport.Reply reply =
        exchange(() -> transport.get(statusUri));
    if (reply.statusCode() == HTTP_NOT_FOUND) {
      throw new ElevatorRequestException(UNKNOWN_REQUEST_MESSAGE);
    }
    if (reply.statusCode() != HTTP_OK) {
      throw unexpectedStatus(reply);
    }
    final AssignmentResult result = readResult(reply.body());
    if (!result.getRequestId().equals(requestId)) {
      // Showing this elevator could send the user to someone else's.
      throw unreadable(reply.body(), new ParseException(
          "The answer is about request " + result.getRequestId()
          + ", not " + requestId + ".", 0));
    }
    return result;
  }

  /** One HTTP call through the transport, for {@link #exchange}. */
  @FunctionalInterface
  private interface Exchange {
    HttpTransport.Reply send() throws IOException, InterruptedException;
  }

  /**
   * Makes one HTTP call and turns a failure to get an answer into a
   * service failure.
   */
  private static HttpTransport.Reply exchange(final Exchange call)
          throws ServiceUnavailableException {
    try {
      return call.send();
    } catch (final IOException e) {
      // Connection refused, time limit (HttpTimeoutException is an
      // IOException), broken connection, ...
      throw new ServiceUnavailableException(
          "The central system could not be reached.", e);
    } catch (final InterruptedException e) {
      // The interface method cannot throw InterruptedException, so keep
      // the interrupt visible to the caller and report the call as failed.
      Thread.currentThread().interrupt();
      throw new ServiceUnavailableException(
          "Interrupted while waiting for the central system.", e);
    }
  }

  /**
   * Reads the result in a 200 answer.
   *
   * @param body The body of the answer.
   * @return The result it describes.
   * @throws ServiceUnavailableException If the body is not a valid result.
   */
  private static AssignmentResult readResult(final String body)
          throws ServiceUnavailableException {
    try {
      final Map<String, Object> answer = FlatJsonParser.parse(body);
      final String requestId = requiredRequestId(answer);
      final String status = requiredText(answer, FIELD_STATUS);
      if (STATUS_ASSIGNED.equals(status)) {
        return AssignmentResult.assigned(
            requestId, requiredText(answer, FIELD_ELEVATOR));
      }
      if (STATUS_WAITING.equals(status)) {
        return AssignmentResult.waiting(requestId);
      }
      throw new ParseException("Unknown status \"" + status + "\".", 0);
    } catch (final ParseException e) {
      throw unreadable(body, e);
    }
  }

  /**
   * Reads the central system's reason in a 400 answer.
   *
   * @param body The body of the answer.
   * @return The reason, to be shown to the user, or a general refusal
   *     message if the body holds no reason.
   */
  private static String readRefusal(final String body) {
    try {
      return requiredText(FlatJsonParser.parse(body), FIELD_ERROR);
    } catch (final ParseException e) {
      // The request was still refused, so trying again would not help:
      // tell the user it was refused, even without the reason.
      return GENERAL_REFUSAL_MESSAGE;
    }
  }

  /**
   * Returns a member that must be a non-blank string.
   *
   * @throws ParseException If it is missing, null, not a string or blank.
   */
  private static String requiredText(final Map<String, Object> answer,
                                     final String name)
          throws ParseException {
    if (answer.get(name) instanceof String text && !text.isBlank()) {
      return text;
    }
    throw new ParseException(
        "\"" + name + "\" is missing or is not a non-blank string.", 0);
  }

  /**
   * Returns the request code of an answer: a non-blank string as it is,
   * or a non-negative integer as its digits, e.g. "1".
   *
   * <p>A number with a fraction or an exponent (1.5, 1.0, 1e3) is not
   * accepted, even when its value is whole: the central system writes a
   * code with plain digits.
   *
   * @throws ParseException If the code is missing, null, blank, negative,
   *     not whole, or neither a string nor a number.
   */
  private static String requiredRequestId(final Map<String, Object> answer)
          throws ParseException {
    final Object value = answer.get(FIELD_REQUEST_ID);
    if (value instanceof String text && !text.isBlank()) {
      return text;
    }
    // FlatJsonParser keeps a number as written, so plain digits have
    // scale 0, and 1.0 or 1e3 do not.
    if (value instanceof BigDecimal number
        && number.scale() == 0 && number.signum() >= 0) {
      return number.toPlainString();
    }
    throw new ParseException("\"" + FIELD_REQUEST_ID + "\" is missing or is"
        + " not a non-blank string or a non-negative integer.", 0);
  }

  private static ServiceUnavailableException unreadable(
      final String body, final ParseException cause) {
    return new ServiceUnavailableException(
        "The central system's answer cannot be read: " + body, cause);
  }

  private static ServiceUnavailableException unexpectedStatus(
      final HttpTransport.Reply reply) {
    return new ServiceUnavailableException(
        "The central system answered with HTTP status "
        + reply.statusCode() + ".",
        new IOException("HTTP " + reply.statusCode() + ": " + reply.body()));
  }

  /**
   * Builds and checks the address of the requests.
   *
   * @throws IllegalArgumentException If the host or port is not valid.
   */
  private static URI requestsUri(final String host, final int port) {
    if (port < MIN_PORT || port > MAX_PORT) {
      throw new IllegalArgumentException("Port must be between " + MIN_PORT
          + " and " + MAX_PORT + ", was " + port + ".");
    }
    final String invalidHost = "Not a valid host: \"" + host + "\".";
    if (host == null || !HOST_CHARACTERS.matcher(host).matches()) {
      throw new IllegalArgumentException(invalidHost);
    }
    try {
      // The URI rejects what is still not a host name or IP address,
      // such as "1:2", which it reads as a broken IPv6 address.
      return new URI(SCHEME, null, host, port, REQUESTS_PATH, null, null)
          .parseServerAuthority();
    } catch (final URISyntaxException e) {
      throw new IllegalArgumentException(invalidHost, e);
    }
  }

  /**
   * Percent-encodes a request code for use as one segment of a URI path,
   * so that a code such as "R 1/2" cannot change the path.
   */
  private static String encodePathSegment(final String value) {
    final StringBuilder encoded = new StringBuilder();
    for (final byte b : value.getBytes(StandardCharsets.UTF_8)) {
      final String character = String.valueOf((char) (b & 0xFF));
      if (UNRESERVED.matcher(character).matches()) {
        encoded.append(character);
      } else {
        // Locale.ROOT: always ASCII hex digits.
        encoded.append(String.format(Locale.ROOT, "%%%02X", b & 0xFF));
      }
    }
    return encoded.toString();
  }
}
