package evaluation.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * The real {@link HttpTransport}: sends the requests with the JDK's
 * {@link HttpClient}, with time limits so that a central system that does
 * not answer cannot freeze a scenario. Same as in elevator-ui.
 */
public final class JdkHttpTransport implements HttpTransport {

  /** How long to wait for the connection to the central system. */
  static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);

  /**
   * How long to wait for the answer once the request is sent. Longer than
   * in elevator-ui, because POST /reset waits for every elevator.
   */
  static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(10);

  private static final String JSON_MEDIA_TYPE = "application/json";

  private final HttpClient client;

  /** Creates the transport and its HTTP client. */
  public JdkHttpTransport() {
    // Plain HTTP/1.1, which com.sun.net.httpserver speaks; the default
    // would ask each connection to upgrade to HTTP/2 first.
    this.client = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(CONNECT_TIMEOUT)
        .build();
  }

  @Override
  public Reply get(final URI uri) throws IOException, InterruptedException {
    return send(newRequest(uri).GET().build());
  }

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
    final HttpResponse<String> response = client.send(request,
        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    return new Reply(response.statusCode(), response.body());
  }
}
