package elevators.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;

/**
 * A {@link BackgroundCaller} for the tests: keeps every call until the
 * test runs it with {@link #runNext}, on the test's own thread. Until
 * then the service is not called, so a test can look at the screen while
 * a call is "still going on".
 */
final class ManualBackgroundCaller implements BackgroundCaller {

  private final Deque<Runnable> pending = new ArrayDeque<>();

  @Override
  public void call(final ServiceCall call,
                   final Consumer<AssignmentResult> onResult,
                   final Consumer<ElevatorRequestException> onFailure) {
    pending.add(() -> {
      final AssignmentResult result;
      try {
        result = call.call();
      } catch (final ElevatorRequestException e) {
        onFailure.accept(e);
        return;
      }
      onResult.accept(result);
    });
  }

  /**
   * Makes the oldest call kept and tells its outcome.
   *
   * @throws IllegalStateException If no call is kept.
   */
  void runNext() {
    if (pending.isEmpty()) {
      throw new IllegalStateException("No call is waiting to be run.");
    }
    pending.remove().run();
  }

  /**
   * Tells how many calls are kept.
   *
   * @return The number of calls not yet run.
   */
  int pendingCount() {
    return pending.size();
  }
}
