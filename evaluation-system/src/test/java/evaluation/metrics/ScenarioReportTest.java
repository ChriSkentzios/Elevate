package evaluation.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import evaluation.model.PassengerRequest;
import evaluation.model.PassengerResult;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScenarioReportTest {

  private static final double DELTA = 1e-9;

  private static PassengerRequest passenger(final String id) {
    return new PassengerRequest(id, 0, 0, 5);
  }

  /** A request that was accepted and completed. */
  private static PassengerResult done(final String id, final String elevator,
                                      final long created,
                                      final long pickedUp,
                                      final long droppedOff) {
    return new PassengerResult(passenger(id), 200, id.substring(1),
        elevator, created, created, pickedUp, droppedOff);
  }

  @Test
  void completedRequestsGiveTheTimes() {
    final ScenarioReport report = ScenarioReport.of(List.of(
        done("P1", "A", 0, 1000, 5000),
        done("P2", "B", 2000, 5000, 9000),
        done("P3", "A", 4000, 6000, 16000)));

    assertEquals(3, report.sent());
    assertEquals(3, report.accepted());
    assertEquals(0, report.rejected());
    assertEquals(3, report.completed());
    assertEquals(0, report.unfinished());
    // Waiting 1000, 3000, 2000.
    assertEquals(2000.0, report.waiting().mean(), DELTA);
    assertEquals(2000.0, report.waiting().median(), DELTA);
    assertEquals(3000.0, report.waiting().max(), DELTA);
    // Travel 4000, 4000, 10000.
    assertEquals(6000.0, report.travel().mean(), DELTA);
    assertEquals(10000.0, report.travel().p95(), DELTA);
    // Total 5000, 7000, 12000.
    assertEquals(8000.0, report.total().mean(), DELTA);
    assertEquals(Map.of("A", 2, "B", 1), report.perElevator());
  }

  @Test
  void unfinishedRequestsAreCountedButNotAveraged() {
    final ScenarioReport report = ScenarioReport.of(List.of(
        done("P1", "A", 0, 1000, 5000),
        // Picked up but never dropped off before the time limit.
        new PassengerResult(passenger("P2"), 200, "2", "B", 0, 10L,
            90000L, null),
        // Assigned but never picked up.
        new PassengerResult(passenger("P3"), 200, "3", "A", 0, 10L, null,
            null),
        // Still waiting for an elevator.
        new PassengerResult(passenger("P4"), 200, "4", null, 0, null, null,
            null)));

    assertEquals(4, report.accepted());
    assertEquals(1, report.completed());
    assertEquals(3, report.unfinished());
    // Only P1 counts: an unfinished request is never a time of 0, and
    // the 90 s wait of P2 does not count either.
    assertEquals(1, report.waiting().count());
    assertEquals(1000.0, report.waiting().mean(), DELTA);
    assertEquals(4000.0, report.travel().mean(), DELTA);
    assertEquals(5000.0, report.total().max(), DELTA);
    assertEquals(Map.of("A", 2, "B", 1), report.perElevator());
  }

  @Test
  void rejectedRequestsAreCountedPerStatus() {
    final ScenarioReport report = ScenarioReport.of(List.of(
        done("P1", "A", 0, 1000, 5000),
        new PassengerResult(passenger("P2"), 503, null, null, 0, null, null,
            null),
        new PassengerResult(passenger("P3"), 503, null, null, 0, null, null,
            null),
        new PassengerResult(passenger("P4"), 400, null, null, 0, null, null,
            null),
        // No answer at all.
        new PassengerResult(passenger("P5"), 0, null, null, 0, null, null,
            null)));

    assertEquals(5, report.sent());
    assertEquals(1, report.accepted());
    assertEquals(4, report.rejected());
    assertEquals(Map.of(0, 1, 400, 1, 503, 2), report.rejectedByStatus());
    assertEquals(0, report.unfinished());
    assertEquals(1, report.completed());
  }

  @Test
  void noPassengersGiveAnEmptyReport() {
    final ScenarioReport report = ScenarioReport.of(List.of());

    assertEquals(0, report.sent());
    assertEquals(Statistics.EMPTY, report.waiting());
    assertEquals(Map.of(), report.perElevator());
  }
}
