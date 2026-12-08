package evaluation.output;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import evaluation.client.CentralClient.BuildingConfig;
import evaluation.metrics.ScenarioReport;
import evaluation.model.PassengerRequest;
import evaluation.model.PassengerResult;
import evaluation.run.RunResult;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class OutputTest {

  private static final PassengerResult DONE = new PassengerResult(
      new PassengerRequest("P001", 0, 0, 7), 200, "1", "A", 0, 12L, 6230L,
      19840L);

  private static final PassengerResult UNFINISHED = new PassengerResult(
      new PassengerRequest("P002", 2000, 5, 0), 200, "2", "B", 2000, 2010L,
      9000L, null);

  private static final PassengerResult REJECTED = new PassengerResult(
      new PassengerRequest("P003", 4000, 1, 2), 503, null, null, 4000, null,
      null, null);

  private static RunResult run() {
    final List<PassengerResult> passengers =
        List.of(DONE, UNFINISHED, REJECTED);
    return new RunResult("morning (seed 42)", new BuildingConfig(10, 2),
        0L, 64_000, true, passengers, ScenarioReport.of(passengers),
        List.of("a \"quoted\" warning"));
  }

  @Test
  void csvHasOneLinePerPassengerAndEmptyMissingTimes() throws Exception {
    final StringWriter out = new StringWriter();

    CsvWriter.write(run(), out);

    assertEquals(CsvWriter.HEADER + "\n"
        + "P001,1,0,7,200,A,0,12,6230,19840,6230,13610,19840\n"
        + "P002,2,5,0,200,B,2000,2010,9000,,7000,,\n"
        + "P003,,1,2,503,,4000,,,,,,\n", out.toString());
  }

  @Test
  void jsonHasTheSummary() {
    final String json = JsonWriter.toJson(run());

    assertTrue(json.contains("\"scenario\": \"morning (seed 42)\""), json);
    assertTrue(json.contains("\"started\": \"1970-01-01T00:00:00Z\""), json);
    assertTrue(json.contains("\"timedOut\": true"), json);
    assertTrue(json.contains("\"completed\": 1,"), json);
    assertTrue(json.contains("\"unfinished\": 1,"), json);
    assertTrue(json.contains("\"rejectedByStatus\": {\"503\": 1}"), json);
    assertTrue(json.contains("\"waitingMs\": {\"count\": 1, \"mean\": "
        + "6230.0, \"median\": 6230.0, \"p95\": 6230.0, \"max\": 6230.0}"),
        json);
    assertTrue(json.contains("\"perElevator\": {\"A\": 1, \"B\": 1}"), json);
    assertTrue(json.contains("\"warnings\": [\"a \\\"quoted\\\" warning\"]"),
        json);
  }

  @Test
  void jsonOfAnEmptyRunHasNullTimes() {
    final RunResult empty = new RunResult("x", new BuildingConfig(3, 2), 0,
        0, false, List.of(), ScenarioReport.of(List.of()), List.of());

    assertTrue(JsonWriter.toJson(empty).contains("\"travelMs\": "
        + "{\"count\": 0, \"mean\": null, \"median\": null, \"p95\": null, "
        + "\"max\": null}"));
  }

  @Test
  void consoleShowsTheTable() {
    final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    ConsoleReport.write(run(),
        new PrintStream(bytes, true, StandardCharsets.UTF_8));

    final String text = bytes.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains("Scenario morning (seed 42): 3 sent, "
        + "2 accepted, 1 rejected (503: 1),"), text);
    assertTrue(text.contains("1 completed, 1 unfinished (time limit "
        + "reached), 64.0 s"), text);
    assertTrue(text.contains(
        "waiting         6.2      6.2      6.2      6.2"), text);
    assertTrue(text.contains(
        "travel         13.6     13.6     13.6     13.6"), text);
    assertTrue(text.contains("per elevator   A: 1  B: 1"), text);
    assertTrue(text.contains("Warning: a \"quoted\" warning"), text);
  }
}
