package evaluation.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import org.junit.jupiter.api.Test;

class EventLogTest {

  private static final long START = 1_000_000L;

  private final EventLog log = new EventLog();

  private static ElevatorEventRecord event(final Type type, final String id,
                                           final long time) {
    return new ElevatorEventRecord("A", type, id, 3, time);
  }

  @Test
  void keepsEventsPerRequest() {
    log.startScenario(START);

    assertTrue(log.add(event(Type.PICKED_UP, "1", START + 100)));
    assertTrue(log.add(event(Type.DROPPED_OFF, "1", START + 900)));

    assertEquals(START + 100, log.find("1", Type.PICKED_UP).timeMs());
    assertEquals(START + 900, log.find("1", Type.DROPPED_OFF).timeMs());
    assertNull(log.find("2", Type.PICKED_UP));
  }

  @Test
  void duplicateKeepsTheFirst() {
    log.startScenario(START);

    assertTrue(log.add(event(Type.PICKED_UP, "1", START + 500)));
    // A repeat of the same event, sent again by the elevator.
    assertFalse(log.add(event(Type.PICKED_UP, "1", START + 500)));
    // An earlier copy that arrived late replaces the later one.
    assertTrue(log.add(event(Type.PICKED_UP, "1", START + 200)));
    assertFalse(log.add(event(Type.PICKED_UP, "1", START + 800)));

    assertEquals(START + 200, log.find("1", Type.PICKED_UP).timeMs());
    assertEquals(3, log.duplicateCount());
  }

  @Test
  void eventBeforeTheRequestIsRecordedIsKept() {
    log.startScenario(START);

    // The event may arrive before the evaluation has recorded the answer
    // of POST /requests: it is kept and joined later.
    assertTrue(log.add(event(Type.PICKED_UP, "7", START + 10)));

    assertEquals("7", log.find("7", Type.PICKED_UP).requestId());
  }

  @Test
  void eventOfThePreviousScenarioIsIgnored() {
    log.startScenario(START);

    assertFalse(log.add(event(Type.DROPPED_OFF, "1", START - 1)));

    assertNull(log.find("1", Type.DROPPED_OFF));
    assertEquals(1, log.earlyCount());
  }

  @Test
  void idleWithoutRequestIdIsCounted() {
    log.startScenario(START);

    assertTrue(log.add(event(Type.IDLE, null, START + 5)));

    assertEquals(1, log.idleCount());
    assertNull(log.find(null, Type.IDLE));
  }

  @Test
  void newScenarioForgetsEverything() {
    log.startScenario(START);
    log.add(event(Type.PICKED_UP, "1", START + 1));
    log.add(event(Type.IDLE, null, START + 2));

    log.startScenario(START + 10_000);

    assertNull(log.find("1", Type.PICKED_UP));
    assertEquals(0, log.idleCount());
    assertEquals(0, log.duplicateCount());
    assertEquals(0, log.earlyCount());
  }

  @Test
  void beforeAnyScenarioEverythingIsKept() {
    assertTrue(log.add(event(Type.PICKED_UP, "1", 0)));
  }
}
