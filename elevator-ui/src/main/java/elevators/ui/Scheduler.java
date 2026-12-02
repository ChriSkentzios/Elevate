package elevators.ui;

import java.time.Duration;

/**
 * Runs a task once, after a delay. The screen logic waits through this
 * interface instead of starting a Swing timer itself, so that the unit
 * tests can pass one with a clock of their own that they move forward.
 */
@FunctionalInterface
public interface Scheduler {

  /**
   * Arranges for a task to run once, after the given delay.
   *
   * @param delay How long to wait before running the task.
   * @param task What to run.
   * @return A handle that stops the task if it has not run yet.
   */
  Cancellable schedule(Duration delay, Runnable task);

  /** Stops a scheduled task that has not run yet. */
  @FunctionalInterface
  interface Cancellable {

    /**
     * Stops the task. Does nothing if it has already run or been stopped.
     */
    void cancel();
  }
}
