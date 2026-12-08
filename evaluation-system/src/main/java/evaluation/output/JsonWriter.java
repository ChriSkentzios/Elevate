package evaluation.output;

import evaluation.json.FlatJson;
import evaluation.metrics.ScenarioReport;
import evaluation.metrics.Statistics;
import evaluation.run.RunResult;
import java.io.IOException;
import java.io.Writer;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Writes the summary of a run as JSON: the scenario, the building and the
 * statistics, to compare runs or draw charts. Times are in ms. The
 * passengers one by one are in the CSV file.
 */
public final class JsonWriter {

  private JsonWriter() {
  }

  /**
   * Writes the summary of a run.
   *
   * @param run The run.
   * @param out Where to write; it is not closed.
   * @throws IOException If writing fails.
   */
  public static void write(final RunResult run, final Writer out)
      throws IOException {
    out.write(toJson(run));
    out.write('\n');
    out.flush();
  }

  /**
   * The summary of a run as JSON text.
   *
   * @param run The run.
   * @return The JSON text, indented.
   */
  public static String toJson(final RunResult run) {
    final ScenarioReport r = run.report();
    final StringJoiner rejected = new StringJoiner(", ", "{", "}");
    for (final Map.Entry<Integer, Integer> entry
        : r.rejectedByStatus().entrySet()) {
      rejected.add(FlatJson.quote(String.valueOf(entry.getKey())) + ": "
          + entry.getValue());
    }
    final StringJoiner perElevator = new StringJoiner(", ", "{", "}");
    for (final Map.Entry<String, Integer> entry
        : r.perElevator().entrySet()) {
      perElevator.add(FlatJson.quote(entry.getKey()) + ": "
          + entry.getValue());
    }
    final StringJoiner warnings = new StringJoiner(", ", "[", "]");
    for (final String warning : run.warnings()) {
      warnings.add(FlatJson.quote(warning));
    }
    return "{\n"
        + "  \"scenario\": " + FlatJson.quote(run.scenario()) + ",\n"
        + "  \"started\": "
        + FlatJson.quote(Instant.ofEpochMilli(run.startEpochMs()).toString())
        + ",\n"
        + "  \"floors\": " + run.building().floors() + ",\n"
        + "  \"elevators\": " + run.building().elevators() + ",\n"
        + "  \"durationMs\": " + run.durationMs() + ",\n"
        + "  \"timedOut\": " + run.timedOut() + ",\n"
        + "  \"sent\": " + r.sent() + ",\n"
        + "  \"accepted\": " + r.accepted() + ",\n"
        + "  \"rejected\": " + r.rejected() + ",\n"
        + "  \"rejectedByStatus\": " + rejected + ",\n"
        + "  \"completed\": " + r.completed() + ",\n"
        + "  \"unfinished\": " + r.unfinished() + ",\n"
        + "  \"waitingMs\": " + stats(r.waiting()) + ",\n"
        + "  \"travelMs\": " + stats(r.travel()) + ",\n"
        + "  \"totalMs\": " + stats(r.total()) + ",\n"
        + "  \"perElevator\": " + perElevator + ",\n"
        + "  \"warnings\": " + warnings + "\n"
        + "}";
  }

  private static String stats(final Statistics s) {
    if (s.count() == 0) {
      return "{\"count\": 0, \"mean\": null, \"median\": null, "
          + "\"p95\": null, \"max\": null}";
    }
    return String.format(Locale.ROOT, "{\"count\": %d, \"mean\": %.1f, "
        + "\"median\": %.1f, \"p95\": %.1f, \"max\": %.1f}", s.count(),
        s.mean(), s.median(), s.p95(), s.max());
  }
}
