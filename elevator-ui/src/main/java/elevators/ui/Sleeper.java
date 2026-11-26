package elevators.ui;

import java.time.Duration;

/**
 * Pauses the current thread for a while. The console waits through this
 * interface instead of calling {@link Thread#sleep} itself, so that the
 * unit tests can pass one that returns at once and records each pause.
 */
@FunctionalInterface
public interface Sleeper {

  /**
   * Pauses for the given time.
   *
   * @param duration How long to pause.
   * @throws InterruptedException If the thread is interrupted while it
   *     pauses.
   */
  void sleep(Duration duration) throws InterruptedException;
}
