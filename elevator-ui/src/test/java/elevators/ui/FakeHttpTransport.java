package elevators.ui;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * An {@link HttpTransport} for the tests: no network. It gives the answers
 * prepared by the test, one per call and in order, and records every call.
 * A call with no answer left fails the test.
 */
final class FakeHttpTransport implements HttpTransport {

  /** One prepared outcome of a call: an answer or a failure. */
  @FunctionalInterface
  private interface Outcome {
    Reply happen() throws IOException, InterruptedException;
  }

  private final Deque<Outcome> outcomes = new ArrayDeque<>();

  private final List<String> calls = new ArrayList<>();

  /**
   * Prepares an answer for the next unanswered call.
   *
   * @param statusCode The HTTP status code of the answer.
   * @param body The body of the answer.
   * @return This transport, so answers can be chained.
   */
  FakeHttpTransport answer(final int statusCode, final String body) {
    outcomes.add(() -> new Reply(statusCode, body));
    return this;
  }

  /**
   * Makes the next unanswered call fail, as with no connection or when a
   * time limit runs out.
   *
   * @param failure What the call throws.
   * @return This transport, so answers can be chained.
   */
  FakeHttpTransport fail(final IOException failure) {
    outcomes.add(() -> {
      throw failure;
    });
    return this;
  }

  /**
   * Makes the next unanswered call end as if the thread was interrupted.
   *
   * @return This transport, so answers can be chained.
   */
  FakeHttpTransport interrupt() {
    outcomes.add(() -> {
      throw new InterruptedException("Interrupted (simulated).");
    });
    return this;
  }

  @Override
  public Reply get(final URI uri) throws IOException, InterruptedException {
    calls.add("GET " + uri);
    return next();
  }

  @Override
  public Reply post(final URI uri, final String jsonBody)
          throws IOException, InterruptedException {
    calls.add("POST " + uri + " " + jsonBody);
    return next();
  }

  /**
   * Returns the calls made so far, in order, e.g.
   * {@code POST http://localhost:8080/requests
   * {"startFloor":0,"destinationFloor":2}}.
   *
   * @return A copy of the recorded calls.
   */
  List<String> calls() {
    return List.copyOf(calls);
  }

  private Reply next() throws IOException, InterruptedException {
    final Outcome outcome = outcomes.poll();
    if (outcome == null) {
      throw new AssertionError("An HTTP call that the test did not expect.");
    }
    return outcome.happen();
  }
}
