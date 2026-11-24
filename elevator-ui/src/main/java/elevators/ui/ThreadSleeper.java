package elevators.ui;

import java.time.Duration;

/**
 * The real {@link Sleeper}: pauses the current thread with
 * {@link Thread#sleep(Duration)}.
 */
public final class ThreadSleeper implements Sleeper {

  /**
   * Pauses the current thread for the given time.
   *
   * @param duration How long to pause.
   * @throws InterruptedException If the thread is interrupted while it
   *     pauses, or was already interrupted. The interrupt is left for the
   *     caller to handle.
   */
  @Override
  public void sleep(final Duration duration) throws InterruptedException {
    Thread.sleep(duration);
  }
}
