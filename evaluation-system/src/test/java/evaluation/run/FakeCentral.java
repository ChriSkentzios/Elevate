package evaluation.run;

import evaluation.client.CentralClient;
import evaluation.client.CentralException;
import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import evaluation.server.EventLog;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A central system and its elevators for the tests, without a network or
 * real waiting. It is also the {@link Sleeper} of the run: each sleep
 * moves the fake clock forward and delivers the elevator events that are
 * due by then to the event log, as the event server would.
 *
 * <p>Each accepted passenger is picked up {@link #PICK_UP_MS} after the
 * request is assigned, and dropped off after 1.9 s per floor plus 3 s for
 * the doors. Elevators are given A, B, A, B, ...
 */
public final class FakeCentral implements CentralClient, Sleeper {

  /** Time from the assignment to the pick-up. */
  public static final long PICK_UP_MS = 4000;

  /** Time per floor, as in the elevator's Path. */
  public static final long FLOOR_MS = 1900;

  /** Time with the doors open, as in the elevator's Path. */
  public static final long DOORS_MS = 3000;

  private final MutableClock clock;

  private final EventLog log;

  private final BuildingConfig building;

  private final List<ElevatorEventRecord> due = new ArrayList<>();

  private final List<String> calls = new ArrayList<>();

  /** Submissions (counting from 1) answered 503. */
  private final Set<Integer> rejected = new HashSet<>();

  /** Submissions answered WAITING, and how long until assigned. */
  private final Map<Integer, Long> waiting = new HashMap<>();

  /** Submissions that are never dropped off. */
  private final Set<Integer> lost = new HashSet<>();

  /** Request id to the time it is assigned, while WAITING. */
  private final Map<String, Long> assignAt = new HashMap<>();

  private final Map<String, int[]> floorsById = new HashMap<>();

  private boolean resetFails;

  private int submissions;

  private int nextId = 1;

  /**
   * Creates the fake.
   *
   * @param time The clock of the run.
   * @param eventLog Where the events are delivered.
   * @param config The building.
   */
  public FakeCentral(final MutableClock time, final EventLog eventLog,
                     final BuildingConfig config) {
    this.clock = time;
    this.log = eventLog;
    this.building = config;
  }

  /**
   * Answers the given submission with 503.
   *
   * @param number The submission, counting from 1.
   * @return This fake.
   */
  public FakeCentral reject(final int number) {
    rejected.add(number);
    return this;
  }

  /**
   * Answers the given submission with WAITING, assigned after a while.
   *
   * @param number The submission, counting from 1.
   * @param afterMs When it is assigned, after the request.
   * @return This fake.
   */
  public FakeCentral waitFor(final int number, final long afterMs) {
    waiting.put(number, afterMs);
    return this;
  }

  /**
   * Never drops off the passenger of the given submission.
   *
   * @param number The submission, counting from 1.
   * @return This fake.
   */
  public FakeCentral lose(final int number) {
    lost.add(number);
    return this;
  }

  /**
   * Delivers an event at the next sleep, whatever its time, as a late
   * event of an earlier scenario.
   *
   * @param event The event.
   * @return This fake.
   */
  public FakeCentral deliverLate(final ElevatorEventRecord event) {
    due.add(event);
    return this;
  }

  /**
   * Makes POST /reset fail as when an elevator is not reset.
   *
   * @return This fake.
   */
  public FakeCentral failReset() {
    resetFails = true;
    return this;
  }

  /**
   * The calls made so far, e.g. {@code submit 0->3}.
   *
   * @return A copy.
   */
  public List<String> calls() {
    return List.copyOf(calls);
  }

  @Override
  public BuildingConfig config() {
    calls.add("config");
    return building;
  }

  @Override
  public void reset() throws CentralException {
    calls.add("reset");
    if (resetFails) {
      throw new CentralException("POST /reset answered 503: "
          + "Elevators not reset: B");
    }
  }

  @Override
  public SubmitResult submit(final int startFloor,
                             final int destinationFloor) {
    submissions++;
    calls.add("submit " + startFloor + "->" + destinationFloor);
    if (rejected.contains(submissions)) {
      return SubmitResult.rejected(503, "The waiting queue is full.");
    }
    final String id = String.valueOf(nextId++);
    final String elevator = (submissions % 2 == 1) ? "A" : "B";
    floorsById.put(id, new int[] {startFloor, destinationFloor});
    if (waiting.containsKey(submissions)) {
      assignAt.put(id, clock.millis() + waiting.get(submissions));
      return new SubmitResult(200, id, false, null, null);
    }
    schedule(id, elevator, clock.millis(), lost.contains(submissions));
    return new SubmitResult(200, id, true, elevator, null);
  }

  @Override
  public List<RequestState> requests() {
    calls.add("requests");
    final List<RequestState> states = new ArrayList<>();
    final Iterator<Map.Entry<String, Long>> it =
        assignAt.entrySet().iterator();
    while (it.hasNext()) {
      final Map.Entry<String, Long> entry = it.next();
      if (entry.getValue() <= clock.millis()) {
        states.add(new RequestState(entry.getKey(), true, "B"));
        schedule(entry.getKey(), "B", entry.getValue(), false);
        it.remove();
      } else {
        states.add(new RequestState(entry.getKey(), false, null));
      }
    }
    return states;
  }

  @Override
  public void sleep(final Duration duration) {
    clock.advance(duration.toMillis());
    due.sort(Comparator.comparingLong(ElevatorEventRecord::timeMs));
    final Iterator<ElevatorEventRecord> it = due.iterator();
    while (it.hasNext()) {
      final ElevatorEventRecord event = it.next();
      if (event.timeMs() <= clock.millis()) {
        log.add(event);
        it.remove();
      }
    }
  }

  private void schedule(final String id, final String elevator,
                        final long assignedAt, final boolean neverDropped) {
    final int[] floors = floorsById.get(id);
    final long pickUp = assignedAt + PICK_UP_MS;
    due.add(new ElevatorEventRecord(elevator, Type.PICKED_UP, id, floors[0],
        pickUp));
    if (!neverDropped) {
      final long dropOff = pickUp
          + FLOOR_MS * Math.abs(floors[1] - floors[0]) + DOORS_MS;
      due.add(new ElevatorEventRecord(elevator, Type.DROPPED_OFF, id,
          floors[1], dropOff));
    }
  }
}
