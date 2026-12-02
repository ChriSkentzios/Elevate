package elevators.ui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * A {@link Scheduler} for the tests, with a clock of its own: nothing runs
 * until the test moves the clock forward with {@link #advance}. It also
 * records every delay it was asked for.
 */
final class ManualScheduler implements Scheduler {

  /** The time on this clock, counted from when it was made. */
  private Duration now = Duration.ZERO;

  /** Tasks not yet run or cancelled, in the order they were scheduled. */
  private final List<Task> pending = new ArrayList<>();

  private final List<Duration> delays = new ArrayList<>();

  @Override
  public Cancellable schedule(final Duration delay, final Runnable task) {
    delays.add(delay);
    final Task scheduled = new Task(now.plus(delay), task);
    pending.add(scheduled);
    return () -> pending.remove(scheduled);
  }

  /**
   * Moves the clock forward and runs, in time order, every task that is
   * due by then, including tasks that those tasks schedule.
   *
   * @param time How far to move the clock.
   */
  void advance(final Duration time) {
    final Duration end = now.plus(time);
    Task next = firstDueBy(end);
    while (next != null) {
      pending.remove(next);
      now = next.due;
      next.action.run();
      next = firstDueBy(end);
    }
    now = end;
  }

  /**
   * Returns the delays asked for so far, in order, cancelled ones too.
   *
   * @return A copy of the recorded delays.
   */
  List<Duration> delays() {
    return List.copyOf(delays);
  }

  /**
   * Tells how many tasks are waiting to run.
   *
   * @return The number of tasks neither run nor cancelled.
   */
  int pendingCount() {
    return pending.size();
  }

  /** The earliest task due by the given time; the first scheduled wins. */
  private Task firstDueBy(final Duration end) {
    Task first = null;
    for (final Task task : pending) {
      if (task.due.compareTo(end) <= 0
          && (first == null || task.due.compareTo(first.due) < 0)) {
        first = task;
      }
    }
    return first;
  }

  /** One scheduled task; compared by identity, so two equal ones differ. */
  private static final class Task {

    private final Duration due;

    private final Runnable action;

    Task(final Duration dueTime, final Runnable task) {
      this.due = dueTime;
      this.action = task;
    }
  }
}
