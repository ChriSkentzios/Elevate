package evaluation.run;

import java.time.Duration;

/**
 * Pauses the current thread for a while. The scenario runner waits
 * through this interface instead of calling {@link Thread#sleep} itself,
 * so that the unit tests can pass one that moves a fake clock forward and
 * returns at once. Same as in elevator-ui.
 */
@FunctionalInterface
public interface Sleeper {

  /** The real sleeper: {@link Thread#sleep(Duration)}. */
  Sleeper THREAD = Thread::sleep;

  /**
   * Pauses for the given time.
   *
   * @param duration How long to pause.
   * @throws InterruptedException If the thread is interrupted while it
   *     pauses.
   */
  void sleep(Duration duration) throws InterruptedException;
}
