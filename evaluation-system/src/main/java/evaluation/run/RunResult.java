package evaluation.run;

import evaluation.client.CentralClient.BuildingConfig;
import evaluation.metrics.ScenarioReport;
import evaluation.model.PassengerResult;
import java.util.List;

/**
 * Everything one run of a scenario produced, for the console and the
 * result files.
 *
 * @param scenario A short description of the scenario, e.g.
 *     {@code morning (seed 42)} or the file name.
 * @param building The building of the central system.
 * @param startEpochMs When the scenario started, in ms since 1970.
 * @param durationMs How long the run took, from the start to the last
 *     drop-off or the time limit.
 * @param timedOut True if the time limit ran out before every accepted
 *     request was completed.
 * @param passengers What happened to each passenger, in the order of the
 *     scenario.
 * @param report The statistics.
 * @param warnings Things that looked wrong during the run, e.g. a
 *     negative time; empty if none.
 */
public record RunResult(String scenario, BuildingConfig building,
                        long startEpochMs, long durationMs,
                        boolean timedOut, List<PassengerResult> passengers,
                        ScenarioReport report, List<String> warnings) {

  /**
   * Keeps read-only copies of the lists.
   */
  public RunResult {
    passengers = List.copyOf(passengers);
    warnings = List.copyOf(warnings);
  }
}
