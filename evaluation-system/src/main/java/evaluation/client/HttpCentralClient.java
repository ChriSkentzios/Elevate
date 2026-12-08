package evaluation.client;

import evaluation.json.FlatJson;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The {@link CentralClient} that talks to the central system over REST,
 * through an {@link HttpTransport}.
 */
public final class HttpCentralClient implements CentralClient {

  /** The address of the central system unless told otherwise. */
  public static final String DEFAULT_BASE_URL = "http://localhost:8080";

  private static final int OK = 200;

  private static final String ASSIGNED = "ASSIGNED";

  private static final String WAITING = "WAITING";

  private final String baseUrl;

  private final HttpTransport transport;

  /**
   * Creates the client.
   *
   * @param centralUrl The address of the central system, e.g.
   *     {@code http://localhost:8080}; a trailing slash is ignored.
   * @param httpTransport How to send the requests.
   * @throws IllegalArgumentException If the address is not an http(s)
   *     URL with a host.
   */
  public HttpCentralClient(final String centralUrl,
                           final HttpTransport httpTransport) {
    this.baseUrl = checkedBaseUrl(centralUrl);
    this.transport = httpTransport;
  }

  /**
   * Checks an address given for the central system.
   *
   * @param url E.g. {@code http://localhost:8080}.
   * @return The address without a trailing slash.
   * @throws IllegalArgumentException If it is not an http(s) URL with a
   *     host.
   */
  public static String checkedBaseUrl(final String url) {
    final String trimmed = (url == null) ? "" : url.strip();
    final String base = trimmed.endsWith("/")
        ? trimmed.substring(0, trimmed.length() - 1)
        : trimmed;
    try {
      final URI uri = new URI(base);
      if (("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
          && uri.getHost() != null) {
        return base;
      }
    } catch (final URISyntaxException e) {
      // Same message as below.
    }
    throw new IllegalArgumentException(
        "Expected an address like http://localhost:8080, got \"" + url
        + "\".");
  }

  @Override
  public BuildingConfig config() throws CentralException,
      InterruptedException {
    final HttpTransport.Reply reply = get("/config");
    expectOk(reply, "GET /config");
    final Map<String, Object> json = object(reply.body(), "GET /config");
    return new BuildingConfig(
        integer(json, "floors", "GET /config"),
        integer(json, "elevators", "GET /config"));
  }

  @Override
  public void reset() throws CentralException, InterruptedException {
    final HttpTransport.Reply reply;
    try {
      reply = transport.post(uri("/reset"), "{}");
    } catch (final IOException e) {
      throw noAnswer("POST /reset", e);
    }
    expectOk(reply, "POST /reset");
  }

  @Override
  public SubmitResult submit(final int startFloor,
                             final int destinationFloor)
      throws InterruptedException {
    final HttpTransport.Reply reply;
    try {
      reply = transport.post(uri("/requests"), "{\"startFloor\": "
          + startFloor + ", \"destinationFloor\": " + destinationFloor + "}");
    } catch (final IOException e) {
      return SubmitResult.rejected(0, "No answer: " + e.getMessage());
    }
    if (reply.statusCode() != OK) {
      return SubmitResult.rejected(reply.statusCode(),
          errorText(reply.body()));
    }
    try {
      final Map<String, Object> json =
          object(reply.body(), "POST /requests");
      final RequestState state = state(json, "POST /requests");
      return new SubmitResult(OK, state.requestId(), state.assigned(),
          state.elevator(), null);
    } catch (final CentralException e) {
      // Accepted or not, the evaluation cannot follow this request.
      return SubmitResult.rejected(0, e.getMessage());
    }
  }

  @Override
  public List<RequestState> requests() throws CentralException,
      InterruptedException {
    final HttpTransport.Reply reply = get("/requests");
    expectOk(reply, "GET /requests");
    final List<Map<String, Object>> array;
    try {
      array = FlatJson.parseObjectArray(reply.body());
    } catch (final ParseException e) {
      throw new CentralException(
          "GET /requests answered with broken JSON: " + e.getMessage(), e);
    }
    final List<RequestState> states = new ArrayList<>(array.size());
    for (final Map<String, Object> json : array) {
      states.add(state(json, "GET /requests"));
    }
    return states;
  }

  private HttpTransport.Reply get(final String path)
      throws CentralException, InterruptedException {
    try {
      return transport.get(uri(path));
    } catch (final IOException e) {
      throw noAnswer("GET " + path, e);
    }
  }

  private URI uri(final String path) {
    return URI.create(baseUrl + path);
  }

  private CentralException noAnswer(final String call, final IOException e) {
    return new CentralException("The central system at " + baseUrl
        + " did not answer " + call + ": " + e, e);
  }

  private static void expectOk(final HttpTransport.Reply reply,
                               final String call) throws CentralException {
    if (reply.statusCode() != OK) {
      throw new CentralException(call + " answered " + reply.statusCode()
          + ": " + errorText(reply.body()));
    }
  }

  /** The text of an {"error": "..."} body, or the body itself. */
  private static String errorText(final String body) {
    try {
      final Object error = FlatJson.parseObject(body).get("error");
      if (error instanceof String text) {
        return text;
      }
    } catch (final ParseException e) {
      // Not JSON: show it as it is.
    }
    return body.isBlank() ? "(no body)" : body.strip();
  }

  private static Map<String, Object> object(final String body,
                                            final String call)
      throws CentralException {
    try {
      return FlatJson.parseObject(body);
    } catch (final ParseException e) {
      throw new CentralException(
          call + " answered with broken JSON: " + e.getMessage(), e);
    }
  }

  private static RequestState state(final Map<String, Object> json,
                                    final String call)
      throws CentralException {
    final Object id = json.get("requestId");
    if (!(id instanceof String) || ((String) id).isBlank()) {
      throw new CentralException(call + " answered without a requestId");
    }
    final Object status = json.get("status");
    if (!ASSIGNED.equals(status) && !WAITING.equals(status)) {
      throw new CentralException(call + " answered an unknown status: "
          + status);
    }
    final Object elevator = json.get("elevator");
    return new RequestState((String) id, ASSIGNED.equals(status),
        (elevator instanceof String letter) ? letter : null);
  }

  private static int integer(final Map<String, Object> json,
                             final String name, final String call)
      throws CentralException {
    if (json.get(name) instanceof BigDecimal number) {
      try {
        return number.intValueExact();
      } catch (final ArithmeticException e) {
        // Same message as below.
      }
    }
    throw new CentralException(call + " answered without a whole number "
        + name);
  }
}
