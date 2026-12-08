package evaluation.run;

import evaluation.client.CentralClient;
import evaluation.client.CentralClient.BuildingConfig;
import evaluation.client.CentralClient.RequestState;
import evaluation.client.CentralClient.SubmitResult;
import evaluation.client.CentralException;
import evaluation.metrics.ScenarioReport;
import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import evaluation.model.PassengerRequest;
import evaluation.model.PassengerResult;
import evaluation.server.EventLog;
import java.io.PrintStream;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Runs one scenario against the central system.
 *
 * <p>The steps are:
 *
 * <ol>
 *   <li>checks that every floor of the scenario exists in the building;
 *   <li>{@code POST /reset}, so that the run starts from a clean state;
 *   <li>sends each passenger's {@code POST /requests} at the time the
 *       scenario says, and asks {@code GET /requests} every
 *       {@value #POLL_MS} ms while some request is WAITING, to learn when
 *       it was assigned;
 *   <li>waits until every accepted request is dropped off, or until the
 *       time limit after the last request runs out;
 *   <li>joins the requests with the elevators' events and computes the
 *       report.
 * </ol>
 *
 * <p>All times are in ms from the start of the scenario. The request is
 * timed by this program's clock, the pick-up and drop-off by the
 * elevator's ({@code timeMs} of the event). Both are the system clock of
 * the computer, so they agree when everything runs on one computer. On
 * different computers the clocks would have to be kept in step, e.g. with
 * NTP; a time that comes out negative is reported as a warning.
 *
 * <p>Time is read from a {@link Clock} and waited through a
 * {@link Sleeper}, so that the tests can run a scenario of minutes
 * without waiting.
 */
public final class ScenarioRunner {

  /** How often WAITING requests are looked up, and the loop runs. */
  public static final long POLL_MS = 500;

  /** How often a progress line is written. */
  static final long PROGRESS_MS = 10_000;

  private static final double MS_PER_SECOND = 1000.0;

  private final CentralClient central;

  private final EventLog log;

  private final Clock clock;

  private final Sleeper sleeper;

  private final PrintStream out;

  /**
   * Creates the runner.
   *
   * @param centralClient How to talk to the central system.
   * @param eventLog Where the event server keeps the elevators' events.
   * @param timeSource Where the time is read from.
   * @param waiter How to wait.
   * @param progress Where progress lines are written.
   */
  public ScenarioRunner(final CentralClient centralClient,
                        final EventLog eventLog, final Clock timeSource,
                        final Sleeper waiter, final PrintStream progress) {
    this.central = centralClient;
    this.log = eventLog;
    this.clock = timeSource;
    this.sleeper = waiter;
    this.out = progress;
  }

  /**
   * Checks that every floor of a scenario exists in the building.
   *
   * @param passengers The scenario.
   * @param building The building of the central system.
   * @throws ScenarioMismatchException If a floor is outside it.
   */
  public static void checkFits(final List<PassengerRequest> passengers,
                               final BuildingConfig building)
      throws ScenarioMismatchException {
    for (final PassengerRequest p : passengers) {
      final int highest = Math.max(p.getStartFloor(),
          p.getDestinationFloor());
      if (highest >= building.floors()) {
        throw new ScenarioMismatchException("Passenger "
            + p.getRequestId() + " uses floor " + highest
            + ", but the central system has floors 0 to "
            + (building.floors() - 1) + ".");
      }
    }
  }

  /**
   * Runs a scenario.
   *
   * @param name A short description of the scenario, for the results.
   * @param scenario The passengers.
   * @param building The building of the central system, from
   *     {@code GET /config}.
   * @param timeoutMs How long to wait after the last request before the
   *     unfinished requests are counted as unfinished.
   * @return What happened.
   * @throws ScenarioMismatchException If a floor is outside the building.
   * @throws CentralException If the reset fails or the central system does
   *     not answer it.
   * @throws InterruptedException If the thread is interrupted.
   */
  public RunResult run(final String name,
                       final List<PassengerRequest> scenario,
                       final BuildingConfig building, final long timeoutMs)
      throws ScenarioMismatchException, CentralException,
      InterruptedException {
    checkFits(scenario, building);
    central.reset();

    final List<PassengerRequest> passengers = new ArrayList<>(scenario);
    passengers.sort(Comparator.comparingLong(
        PassengerRequest::getSubmitTimeMs));
    final long start = clock.millis();
    log.startScenario(start);
    out.println("Scenario " + name + ": " + passengers.size()
        + " passengers, " + building.floors() + " floors, "
        + building.elevators() + " elevators.");

    final List<Tracked> sent = new ArrayList<>();
    final List<String> warnings = new ArrayList<>();
    int next = 0;
    long lastSentMs = 0;
    long nextPollMs = 0;
    long nextProgressMs = PROGRESS_MS;
    boolean timedOut = false;
    boolean pollFailed = false;

    while (true) {
      long now = clock.millis() - start;
      while (next < passengers.size()
          && passengers.get(next).getSubmitTimeMs() <= now) {
        sent.add(submit(passengers.get(next), start));
        next++;
        now = clock.millis() - start;
        lastSentMs = now;
      }
      final boolean allSent = next == passengers.size();

      if (now >= nextPollMs && hasWaiting(sent)) {
        try {
          poll(sent, now);
        } catch (final CentralException e) {
          if (!pollFailed) {
            warnings.add("GET /requests failed: " + e.getMessage());
            pollFailed = true;
          }
        }
        nextPollMs = now + POLL_MS;
      }

      if (allSent && allDroppedOff(sent)) {
        break;
      }
      final long deadline = lastSentMs + timeoutMs;
      if (allSent && now >= deadline) {
        timedOut = true;
        break;
      }
      if (now >= nextProgressMs) {
        progress(sent, now);
        nextProgressMs = now + PROGRESS_MS;
      }

      long wake = now + POLL_MS;
      if (next < passengers.size()) {
        wake = Math.min(wake, passengers.get(next).getSubmitTimeMs());
      } else {
        wake = Math.min(wake, deadline);
      }
      sleeper.sleep(Duration.ofMillis(Math.max(wake - now, 1)));
    }

    final long endMs = clock.millis() - start;
    final List<PassengerResult> results = new ArrayList<>(sent.size());
    long lastDropOffMs = 0;
    for (final Tracked tracked : sent) {
      final PassengerResult result = result(tracked, start, warnings);
      results.add(result);
      if (result.droppedOffMs() != null) {
        lastDropOffMs = Math.max(lastDropOffMs, result.droppedOffMs());
      }
    }
    final long durationMs = timedOut ? endMs : lastDropOffMs;
    if (log.earlyCount() > 0) {
      warnings.add(log.earlyCount() + " event(s) from before the start "
          + "were ignored.");
    }
    return new RunResult(name, building, start, durationMs, timedOut,
        results, ScenarioReport.of(results), warnings);
  }

  private Tracked submit(final PassengerRequest passenger, final long start)
      throws InterruptedException {
    final long createdMs = clock.millis() - start;
    final SubmitResult answer = central.submit(passenger.getStartFloor(),
        passenger.getDestinationFloor());
    final Tracked tracked = new Tracked(passenger, answer, createdMs);
    if (answer.assigned()) {
      tracked.assignedMs = clock.millis() - start;
      tracked.elevator = answer.elevator();
    }
    final String outcome;
    if (answer.requestId() == null) {
      outcome = "rejected"
          + (answer.httpStatus() == 0 ? "" : " " + answer.httpStatus())
          + ": " + answer.error();
    } else if (answer.assigned()) {
      outcome = "request " + answer.requestId() + ", elevator "
          + answer.elevator();
    } else {
      outcome = "request " + answer.requestId() + ", waiting";
    }
    out.println(String.format(Locale.ROOT, "%7.1fs  %s %d->%d  %s",
        createdMs / MS_PER_SECOND, passenger.getRequestId(),
        passenger.getStartFloor(), passenger.getDestinationFloor(),
        outcome));
    return tracked;
  }

  private void poll(final List<Tracked> sent, final long now)
      throws CentralException, InterruptedException {
    final List<RequestState> states = central.requests();
    for (final Tracked tracked : sent) {
      if (tracked.isWaiting()) {
        for (final RequestState state : states) {
          if (state.assigned()
              && state.requestId().equals(tracked.answer.requestId())) {
            tracked.assignedMs = now;
            tracked.elevator = state.elevator();
          }
        }
      }
    }
  }

  private static boolean hasWaiting(final List<Tracked> sent) {
    for (final Tracked tracked : sent) {
      if (tracked.isWaiting()) {
        return true;
      }
    }
    return false;
  }

  private boolean allDroppedOff(final List<Tracked> sent) {
    for (final Tracked tracked : sent) {
      if (tracked.answer.requestId() != null
          && log.find(tracked.answer.requestId(), Type.DROPPED_OFF) == null) {
        return false;
      }
    }
    return true;
  }

  private void progress(final List<Tracked> sent, final long now) {
    int delivered = 0;
    int riding = 0;
    int waiting = 0;
    for (final Tracked tracked : sent) {
      final String id = tracked.answer.requestId();
      if (id == null) {
        continue;
      }
      if (log.find(id, Type.DROPPED_OFF) != null) {
        delivered++;
      } else if (log.find(id, Type.PICKED_UP) != null) {
        riding++;
      } else {
        waiting++;
      }
    }
    out.println(String.format(Locale.ROOT,
        "%7.1fs  %d delivered, %d riding, %d waiting",
        now / MS_PER_SECOND, delivered, riding, waiting));
  }

  private PassengerResult result(final Tracked tracked, final long start,
                                 final List<String> warnings) {
    final String id = tracked.answer.requestId();
    Long pickedUpMs = null;
    Long droppedOffMs = null;
    String elevator = tracked.elevator;
    if (id != null) {
      final ElevatorEventRecord pickUp = log.find(id, Type.PICKED_UP);
      final ElevatorEventRecord dropOff = log.find(id, Type.DROPPED_OFF);
      if (pickUp != null) {
        pickedUpMs = pickUp.timeMs() - start;
        elevator = pickUp.elevator();
      }
      if (dropOff != null) {
        droppedOffMs = dropOff.timeMs() - start;
      }
    }
    final String name = tracked.passenger.getRequestId();
    if (pickedUpMs != null && pickedUpMs < tracked.createdMs) {
      warnings.add(name + " was picked up before its request was sent; "
          + "do the clocks of the computers differ?");
    }
    if (droppedOffMs != null && pickedUpMs == null) {
      warnings.add(name + " was dropped off, but no PICKED_UP arrived.");
    }
    return new PassengerResult(tracked.passenger, tracked.answer.httpStatus(),
        id, elevator, tracked.createdMs, tracked.assignedMs, pickedUpMs,
        droppedOffMs);
  }

  /** A passenger whose request was sent, and what is known about it. */
  private static final class Tracked {

    private final PassengerRequest passenger;

    private final SubmitResult answer;

    private final long createdMs;

    private Long assignedMs;

    private String elevator;

    Tracked(final PassengerRequest who, final SubmitResult reply,
            final long sentMs) {
      this.passenger = who;
      this.answer = reply;
      this.createdMs = sentMs;
    }

    /** Accepted, but no elevator assigned yet. */
    boolean isWaiting() {
      return answer.requestId() != null && assignedMs == null;
    }
  }
}
