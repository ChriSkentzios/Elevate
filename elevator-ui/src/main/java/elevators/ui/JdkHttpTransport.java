package elevators.ui;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * The real {@link HttpTransport}: sends the requests with the JDK's
 * {@link HttpClient}.
 *
 * <p>Both waits have a time limit, so that a central system that is down
 * or does not answer cannot freeze the console: the user is told that the
 * system does not respond and can try again.
 */
public final class JdkHttpTransport implements HttpTransport {

  /** How long to wait for the connection to the central system. */
  static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);

  /** How long to wait for the answer once the request is sent. */
  static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(5);

  private static final String JSON_MEDIA_TYPE = "application/json";

  private final HttpClient client;

  /**
   * Creates the transport and its HTTP client. Nothing is sent until the
   * first request.
   */
  public JdkHttpTransport() {
    // Plain HTTP/1.1, which every simple server speaks. The default would
    // ask each new connection to upgrade to HTTP/2 first, which the
    // contract does not need.
    this.client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(CONNECT_TIMEOUT)
        .build();
  }

  /**
   * Sends a GET request and waits for the answer, within the time limits.
   *
   * @param uri Where to send it.
   * @return The status code and body of the answer.
   * @throws IOException If no answer arrived in time, or at all.
   * @throws InterruptedException If the thread was interrupted while it
   *     waited.
   */
  @Override
  public Reply get(final URI uri) throws IOException, InterruptedException {
    return send(newRequest(uri).GET().build());
  }

  /**
   * Sends a POST request with a JSON body in UTF-8 and waits for the
   * answer, within the time limits.
   *
   * @param uri Where to send it.
   * @param jsonBody The body, a JSON text.
   * @return The status code and body of the answer.
   * @throws IOException If no answer arrived in time, or at all.
   * @throws InterruptedException If the thread was interrupted while it
   *     waited.
   */
  @Override
  public Reply post(final URI uri, final String jsonBody)
          throws IOException, InterruptedException {
    return send(newRequest(uri)
        .header("Content-Type", JSON_MEDIA_TYPE)
        .POST(HttpRequest.BodyPublishers.ofString(
            jsonBody, StandardCharsets.UTF_8))
        .build());
  }

  private static HttpRequest.Builder newRequest(final URI uri) {
    return HttpRequest.newBuilder(uri)
        .timeout(RESPONSE_TIMEOUT)
        .header("Accept", JSON_MEDIA_TYPE);
  }

  private Reply send(final HttpRequest request)
          throws IOException, InterruptedException {
    // The body is read as UTF-8, as agreed, whatever the server declares.
    final HttpResponse<String> response = client.send(request,
        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    return new Reply(response.statusCode(), response.body());
  }
}
