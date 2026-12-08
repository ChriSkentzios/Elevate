package evaluation.client;

import java.io.IOException;
import java.net.URI;

/**
 * Sends one HTTP request and returns the answer. The client of the
 * central system makes its calls through this interface instead of using
 * the HTTP client itself, so that the unit tests can pass one that gives
 * prepared answers without a network. Same as in elevator-ui.
 */
public interface HttpTransport {

  /**
   * Sends a GET request.
   *
   * @param uri Where to send it.
   * @return The status code and body of the answer.
   * @throws IOException If no answer arrived: no connection, a time limit
   *     ran out, or the connection broke.
   * @throws InterruptedException If the thread was interrupted while it
   *     waited for the answer.
   */
  Reply get(URI uri) throws IOException, InterruptedException;

  /**
   * Sends a POST request with a JSON body.
   *
   * @param uri Where to send it.
   * @param jsonBody The body, a JSON text.
   * @return The status code and body of the answer.
   * @throws IOException If no answer arrived: no connection, a time limit
   *     ran out, or the connection broke.
   * @throws InterruptedException If the thread was interrupted while it
   *     waited for the answer.
   */
  Reply post(URI uri, String jsonBody)
      throws IOException, InterruptedException;

  /**
   * The answer to an HTTP request.
   *
   * @param statusCode The HTTP status code, e.g. 200 or 404.
   * @param body The body of the answer, empty if it had none.
   */
  record Reply(int statusCode, String body) {
  }
}
