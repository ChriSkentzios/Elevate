package evaluation.output;

import evaluation.metrics.ScenarioReport;
import evaluation.metrics.Statistics;
import evaluation.run.RunResult;
import java.io.PrintStream;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;

/**
 * Writes the summary of a run as a small table, e.g.
 *
 * <pre>
 * Scenario morning (seed 42): 20 sent, 20 accepted, 0 rejected,
 *   18 completed, 2 unfinished (time limit reached)
 *
 *                 avg      p50      p95      max   (s)
 * waiting        21.4     18.0     47.9     55.1
 * travel         17.8     16.2     33.0     36.4
 * total          39.2     35.5     71.3     80.2
 *
 * per elevator   A: 10  B: 10
 * </pre>
 */
public final class ConsoleReport {

  private static final double MS_PER_SECOND = 1000.0;

  private ConsoleReport() {
  }

  /**
   * Writes the summary.
   *
   * @param run The run.
   * @param out Where to write it.
   */
  public static void write(final RunResult run, final PrintStream out) {
    final ScenarioReport r = run.report();
    out.println();
    out.println("Scenario " + run.scenario() + ": " + r.sent() + " sent, "
        + r.accepted() + " accepted, " + r.rejected() + " rejected"
        + rejectedDetail(r) + ",");
    out.println("  " + r.completed() + " completed, " + r.unfinished()
        + " unfinished" + (run.timedOut() ? " (time limit reached)" : "")
        + String.format(Locale.ROOT, ", %.1f s", seconds(run.durationMs())));
    out.println();
    out.println(String.format(Locale.ROOT, "%-10s %8s %8s %8s %8s   (s)",
        "", "avg", "p50", "p95", "max"));
    row(out, "waiting", r.waiting());
    row(out, "travel", r.travel());
    row(out, "total", r.total());
    out.println();
    final StringJoiner elevators = new StringJoiner("  ");
    for (final Map.Entry<String, Integer> entry
        : r.perElevator().entrySet()) {
      elevators.add(entry.getKey() + ": " + entry.getValue());
    }
    out.println("per elevator   "
        + (elevators.length() == 0 ? "-" : elevators.toString()));
    for (final String warning : run.warnings()) {
      out.println("Warning: " + warning);
    }
  }

  private static String rejectedDetail(final ScenarioReport r) {
    if (r.rejectedByStatus().isEmpty()) {
      return "";
    }
    final StringJoiner detail = new StringJoiner(", ", " (", ")");
    for (final Map.Entry<Integer, Integer> entry
        : r.rejectedByStatus().entrySet()) {
      final String code = (entry.getKey() == 0)
          ? "no answer"
          : String.valueOf(entry.getKey());
      detail.add(code + ": " + entry.getValue());
    }
    return detail.toString();
  }

  private static void row(final PrintStream out, final String name,
                          final Statistics s) {
    if (s.count() == 0) {
      out.println(String.format(Locale.ROOT, "%-10s %8s %8s %8s %8s", name,
          "-", "-", "-", "-"));
      return;
    }
    out.println(String.format(Locale.ROOT, "%-10s %8.1f %8.1f %8.1f %8.1f",
        name, seconds(s.mean()), seconds(s.median()), seconds(s.p95()),
        seconds(s.max())));
  }

  private static double seconds(final double ms) {
    return ms / MS_PER_SECOND;
  }
}
