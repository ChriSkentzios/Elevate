package evaluation.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import evaluation.client.CentralClient.BuildingConfig;
import evaluation.client.CentralException;
import evaluation.metrics.ScenarioReport;
import evaluation.model.ElevatorEventRecord;
import evaluation.model.ElevatorEventRecord.Type;
import evaluation.model.PassengerRequest;
import evaluation.model.PassengerResult;
import evaluation.server.EventLog;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScenarioRunnerTest {

  private static final long EPOCH = 1_765_000_000_000L;

  private static final BuildingConfig BUILDING = new BuildingConfig(10, 2);

  private static final long TIMEOUT_MS = 600_000;

  private final MutableClock clock = new MutableClock(EPOCH);

  private final EventLog log = new EventLog();

  private final FakeCentral central = new FakeCentral(clock, log, BUILDING);

  private final ByteArrayOutputStream progress = new ByteArrayOutputStream();

  private final ScenarioRunner runner = new ScenarioRunner(central, log,
      clock, central, new PrintStream(progress, true, StandardCharsets.UTF_8));

  /** Three passengers, two seconds apart: 0->3, 5->0, 2->9. */
  private static final List<PassengerRequest> THREE = List.of(
      new PassengerRequest("P001", 0, 0, 3),
      new PassengerRequest("P002", 2000, 5, 0),
      new PassengerRequest("P003", 4000, 2, 9));

  /** Trip time of a passenger: 1.9 s per floor plus 3 s for the doors. */
  private static long trip(final int floors) {
    return FakeCentral.FLOOR_MS * floors + FakeCentral.DOORS_MS;
  }

  @Test
  void smallScenarioRunsToTheEnd() throws Exception {
    final RunResult run = runner.run("test", THREE, BUILDING, TIMEOUT_MS);

    assertEquals(List.of("reset", "submit 0->3", "submit 5->0",
        "submit 2->9"), central.calls());
    assertFalse(run.timedOut());
    final List<PassengerResult> p = run.passengers();
    // Each request is sent exactly at its time.
    assertEquals(0, p.get(0).createdMs());
    assertEquals(2000, p.get(1).createdMs());
    assertEquals(4000, p.get(2).createdMs());
    // Assigned at once, picked up 4 s later, then the trip.
    assertEquals(0L, p.get(0).assignedMs());
    assertEquals(4000L, p.get(0).pickedUpMs());
    assertEquals(4000L + trip(3), p.get(0).droppedOffMs());
    assertEquals("1", p.get(0).requestId());
    assertEquals("A", p.get(0).elevator());
    assertEquals("B", p.get(1).elevator());

    final ScenarioReport r = run.report();
    assertEquals(3, r.sent());
    assertEquals(3, r.completed());
    assertEquals(0, r.unfinished());
    assertEquals(4000.0, r.waiting().mean(), 1e-9);
    assertEquals(4000.0 + trip(7), r.total().max(), 1e-9);
    assertEquals(Map.of("A", 2, "B", 1), r.perElevator());
    // The run ends with the last drop-off: P003 at 4 + 4 + 16.3 s.
    assertEquals(4000 + 4000 + trip(7), run.durationMs());
    assertTrue(run.warnings().isEmpty(), run.warnings().toString());
    assertTrue(progress.toString(StandardCharsets.UTF_8)
        .contains("P002 5->0  request 2, elevator B"));
  }

  @Test
  void waitingRequestIsAssignedByPolling() throws Exception {
    central.waitFor(2, 3000);

    final RunResult run = runner.run("test", THREE, BUILDING, TIMEOUT_MS);

    final PassengerResult waited = run.passengers().get(1);
    assertEquals("B", waited.elevator());
    // Sent at 2 s, assigned at 5 s, seen by the poll at most 0.5 s later.
    final long assigned = waited.assignedMs();
    assertTrue(assigned >= 5000 && assigned <= 5000 + ScenarioRunner.POLL_MS,
        "assigned at " + assigned);
    assertEquals(9000L, waited.pickedUpMs());
    assertEquals(3, run.report().completed());
    assertTrue(central.calls().contains("requests"));
  }

  @Test
  void rejectedRequestIsCountedAndNotFollowed() throws Exception {
    central.reject(2);

    final RunResult run = runner.run("test", THREE, BUILDING, TIMEOUT_MS);

    final PassengerResult rejected = run.passengers().get(1);
    assertEquals(503, rejected.httpStatus());
    assertNull(rejected.requestId());
    assertEquals(1, run.report().rejected());
    assertEquals(Map.of(503, 1), run.report().rejectedByStatus());
    assertEquals(2, run.report().completed());
    assertEquals(0, run.report().unfinished());
    assertFalse(run.timedOut());
  }

  @Test
  void unfinishedRequestStopsAtTheTimeLimit() throws Exception {
    central.lose(1);

    final RunResult run = runner.run("test", THREE, BUILDING, 60_000);

    assertTrue(run.timedOut());
    // The limit counts from the last request, sent at 4 s.
    assertEquals(4000 + 60_000, run.durationMs());
    final PassengerResult lost = run.passengers().get(0);
    assertEquals(4000L, lost.pickedUpMs());
    assertNull(lost.droppedOffMs());
    assertEquals(2, run.report().completed());
    assertEquals(1, run.report().unfinished());
    // Never a time of 0: only the two completed trips are averaged.
    assertEquals(2, run.report().total().count());
  }

  @Test
  void failedResetStopsBeforeAnyRequest() {
    central.failReset();

    final CentralException e = assertThrows(CentralException.class,
        () -> runner.run("test", THREE, BUILDING, TIMEOUT_MS));

    assertTrue(e.getMessage().contains("Elevators not reset: B"));
    assertEquals(List.of("reset"), central.calls());
  }

  @Test
  void scenarioOutsideTheBuildingIsRefused() {
    final List<PassengerRequest> tooHigh = List.of(
        new PassengerRequest("P001", 0, 0, 12));

    final ScenarioMismatchException e = assertThrows(
        ScenarioMismatchException.class,
        () -> runner.run("test", tooHigh, BUILDING, TIMEOUT_MS));

    assertEquals("Passenger P001 uses floor 12, but the central system has "
        + "floors 0 to 9.", e.getMessage());
    assertTrue(central.calls().isEmpty());
  }

  @Test
  void lateEventOfThePreviousScenarioIsIgnored() throws Exception {
    // A drop-off of request "1" of the previous scenario, from before the
    // reset, that arrives during this run.
    central.deliverLate(new ElevatorEventRecord("A", Type.DROPPED_OFF, "1",
        3, EPOCH - 5000));

    final RunResult run = runner.run("test", THREE, BUILDING, TIMEOUT_MS);

    assertEquals(4000L + trip(3), run.passengers().get(0).droppedOffMs());
    assertEquals(List.of("1 event(s) from before the start were ignored."),
        run.warnings());
  }
}
