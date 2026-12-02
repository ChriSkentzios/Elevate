package elevators.ui;

import java.time.Duration;
import javax.swing.Timer;

/**
 * The real {@link Scheduler}: runs each task once, with a
 * {@link javax.swing.Timer}, on the Swing event dispatch thread.
 *
 * <p>The timer does not repeat. The screen schedules the next status
 * check only after the answer to the last one has arrived, so checks can
 * never pile up while the central system is slow to answer.
 */
public final class SwingTimerScheduler implements Scheduler {

  /**
   * Starts a timer that runs the task once, on the event dispatch thread.
   *
   * @param delay How long to wait before running the task.
   * @param task What to run.
   * @return A handle that stops the timer.
   * @throws ArithmeticException If the delay is longer than about 24 days.
   */
  @Override
  public Cancellable schedule(final Duration delay, final Runnable task) {
    final Timer timer = new Timer(
        Math.toIntExact(delay.toMillis()), event -> task.run());
    timer.setRepeats(false);
    timer.start();
    return timer::stop;
  }
}
