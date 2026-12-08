package evaluation.server;

import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * Keeps the elevator events of the scenario that is running, per request
 * id. The server thread adds events while the scenario runner reads them,
 * so every method is synchronized.
 *
 * <p>Events are joined with the requests only at the end, so it does not
 * matter if an event arrives before the central system's answer to
 * {@code POST /requests} is recorded.
 *
 * <p>An elevator repeats an event when it gets no answer, so the same
 * event may arrive twice. Only one event of each type is kept per request:
 * the one that happened first (the smallest {@code timeMs}).
 *
 * <p>Request ids start again from 1 after the central system's
 * {@code POST /reset}, so a late event of the previous scenario could be
 * taken for one of this scenario. Events that happened before the start of
 * the scenario are therefore ignored.
 */
public final class EventLog {

  /** Per request id, the first event of each type. */
  private final Map<String, Map<Type, ElevatorEventRecord>> byRequest =
      new HashMap<>();

  /** Events that happened before this time are ignored. */
  private long startEpochMs = Long.MIN_VALUE;

  private int idleCount;

  private int duplicateCount;

  private int earlyCount;

  /**
   * Forgets every event and starts keeping those of a new scenario.
   *
   * @param scenarioStartEpochMs When the scenario starts, in ms since
   *     1970; earlier events are ignored from now on.
   */
  public synchronized void startScenario(final long scenarioStartEpochMs) {
    byRequest.clear();
    startEpochMs = scenarioStartEpochMs;
    idleCount = 0;
    duplicateCount = 0;
    earlyCount = 0;
  }

  /**
   * Records an event.
   *
   * @param event The event, as it arrived.
   * @return True if it was kept; false if it happened before the scenario
   *     started or is a later copy of an event already kept.
   */
  public synchronized boolean add(final ElevatorEventRecord event) {
    if (event.timeMs() < startEpochMs) {
      earlyCount++;
      return false;
    }
    if (event.type() == Type.IDLE) {
      idleCount++;
      return true;
    }
    final Map<Type, ElevatorEventRecord> events = byRequest.computeIfAbsent(
        event.requestId(), id -> new EnumMap<>(Type.class));
    final ElevatorEventRecord earlier = events.get(event.type());
    if (earlier != null) {
      duplicateCount++;
      if (earlier.timeMs() <= event.timeMs()) {
        return false;
      }
    }
    events.put(event.type(), event);
    return true;
  }

  /**
   * Finds the event of the given type for a request.
   *
   * @param requestId The central system's request id.
   * @param type {@link Type#PICKED_UP} or {@link Type#DROPPED_OFF}.
   * @return The first such event, or null if none has arrived.
   */
  public synchronized ElevatorEventRecord find(final String requestId,
                                               final Type type) {
    final Map<Type, ElevatorEventRecord> events = byRequest.get(requestId);
    return (events == null) ? null : events.get(type);
  }

  /**
   * How many {@link Type#IDLE} events arrived in this scenario.
   *
   * @return The count.
   */
  public synchronized int idleCount() {
    return idleCount;
  }

  /**
   * How many copies of events already kept arrived in this scenario.
   *
   * @return The count.
   */
  public synchronized int duplicateCount() {
    return duplicateCount;
  }

  /**
   * How many events were ignored because they happened before the
   * scenario started.
   *
   * @return The count.
   */
  public synchronized int earlyCount() {
    return earlyCount;
  }
}
