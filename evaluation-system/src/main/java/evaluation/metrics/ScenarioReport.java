package evaluation.metrics;

import evaluation.model.PassengerResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * The results of one scenario: how many requests were sent, accepted,
 * rejected, completed and left unfinished, the statistics of the times,
 * and how many requests each elevator got.
 *
 * <p>The time statistics cover the completed requests only. An unfinished
 * request is counted as unfinished, never as a time of 0, and a rejected
 * request is counted as rejected, so that neither makes the times look
 * better than they were.
 *
 * @param sent How many requests were sent to the central system.
 * @param accepted How many it accepted.
 * @param rejectedByStatus How many it rejected, per status code of the
 *     answer (0 when no answer arrived), smallest code first.
 * @param completed How many accepted requests reached the destination.
 * @param unfinished How many accepted requests did not, before the time
 *     limit.
 * @param waiting Time from the request to getting in, in ms.
 * @param travel Time inside the elevator, in ms.
 * @param total Time from the request to getting out, in ms.
 * @param perElevator Accepted requests per elevator letter, in letter
 *     order; those not yet assigned are left out.
 */
public record ScenarioReport(int sent, int accepted,
                             SortedMap<Integer, Integer> rejectedByStatus,
                             int completed, int unfinished,
                             Statistics waiting, Statistics travel,
                             Statistics total,
                             SortedMap<String, Integer> perElevator) {

  /**
   * Keeps read-only copies of the maps.
   */
  public ScenarioReport {
    rejectedByStatus =
        Collections.unmodifiableSortedMap(new TreeMap<>(rejectedByStatus));
    perElevator =
        Collections.unmodifiableSortedMap(new TreeMap<>(perElevator));
  }

  /**
   * Computes the report of a scenario from what happened to each of its
   * passengers.
   *
   * @param results One result per passenger.
   * @return The report.
   */
  public static ScenarioReport of(final List<PassengerResult> results) {
    int accepted = 0;
    int completed = 0;
    final SortedMap<Integer, Integer> rejected = new TreeMap<>();
    final SortedMap<String, Integer> perElevator = new TreeMap<>();
    final List<PassengerResult> done = new ArrayList<>();

    for (final PassengerResult result : results) {
      if (!result.isAccepted()) {
        rejected.merge(result.httpStatus(), 1, Integer::sum);
        continue;
      }
      accepted++;
      if (result.elevator() != null) {
        perElevator.merge(result.elevator(), 1, Integer::sum);
      }
      if (result.isCompleted()) {
        completed++;
        done.add(result);
      }
    }

    return new ScenarioReport(results.size(), accepted, rejected,
        completed, accepted - completed,
        statistics(done, PassengerResult::waitingMs),
        statistics(done, PassengerResult::travelMs),
        statistics(done, PassengerResult::totalMs),
        perElevator);
  }

  /**
   * How many requests the central system rejected, whatever the reason.
   *
   * @return The sum of {@link #rejectedByStatus()}.
   */
  public int rejected() {
    int sum = 0;
    for (final Map.Entry<Integer, Integer> entry
        : rejectedByStatus.entrySet()) {
      sum += entry.getValue();
    }
    return sum;
  }

  private static Statistics statistics(
      final List<PassengerResult> results,
      final Function<PassengerResult, Double> time) {
    final List<Double> values = new ArrayList<>();
    for (final PassengerResult result : results) {
      final Double value = time.apply(result);
      if (value != null) {
        values.add(value);
      }
    }
    return Statistics.of(values);
  }
}
