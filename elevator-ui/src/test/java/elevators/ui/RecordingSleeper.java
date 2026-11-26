package elevators.ui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * A {@link Sleeper} for the tests: returns at once and records every pause
 * it was asked for, so a test can check the waiting without waiting.
 */
final class RecordingSleeper implements Sleeper {

  private final List<Duration> pauses = new ArrayList<>();

  @Override
  public void sleep(final Duration duration) {
    pauses.add(duration);
  }

  /**
   * Returns the pauses asked for so far, in order.
   *
   * @return A copy of the recorded pauses.
   */
  List<Duration> pauses() {
    return List.copyOf(pauses);
  }
}
