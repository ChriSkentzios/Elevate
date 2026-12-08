package evaluation.metrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Summary statistics of a list of times: mean, median, 95th percentile
 * and maximum.
 *
 * <p>The median is the middle value, or the mean of the two middle values
 * when there is an even number of them. The 95th percentile uses the
 * nearest-rank method: the smallest value with at least 95% of the values
 * at or below it, so for the values 1 to 100 it is 95. It is always one of
 * the measured values.
 *
 * @param count How many values there were.
 * @param mean Their mean, or 0 if there were none.
 * @param median Their median, or 0 if there were none.
 * @param p95 Their 95th percentile, or 0 if there were none.
 * @param max Their maximum, or 0 if there were none.
 */
public record Statistics(int count, double mean, double median, double p95,
                         double max) {

  private static final double P95 = 95.0;

  private static final double HUNDRED = 100.0;

  /** The statistics of no values at all: everything 0. */
  public static final Statistics EMPTY = new Statistics(0, 0, 0, 0, 0);

  /**
   * Computes the statistics of the given values.
   *
   * @param values The values, in any order; none may be null.
   * @return Their statistics, or {@link #EMPTY} if there are none.
   */
  public static Statistics of(final List<Double> values) {
    if (values.isEmpty()) {
      return EMPTY;
    }
    final List<Double> sorted = new ArrayList<>(values);
    Collections.sort(sorted);
    final int n = sorted.size();

    double sum = 0;
    for (final double value : sorted) {
      sum += value;
    }
    final double median = (n % 2 == 1)
        ? sorted.get(n / 2)
        : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
    return new Statistics(n, sum / n, median, percentile(sorted, P95),
        sorted.get(n - 1));
  }

  /**
   * The nearest-rank percentile of values that are already sorted.
   *
   * @param sorted The values, smallest first; at least one.
   * @param percent The percentile, above 0 and at most 100.
   * @return The smallest value with at least that percent of the values
   *     at or below it.
   */
  static double percentile(final List<Double> sorted, final double percent) {
    final int rank = (int) Math.ceil(percent / HUNDRED * sorted.size());
    return sorted.get(Math.max(rank, 1) - 1);
  }
}
