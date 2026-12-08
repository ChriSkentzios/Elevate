package evaluation.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatisticsTest {

  private static final double DELTA = 1e-9;

  @Test
  void oneToHundred() {
    final List<Double> values = new ArrayList<>();
    // In reverse order, so that the sorting is tested too.
    for (int i = 100; i >= 1; i--) {
      values.add((double) i);
    }

    final Statistics stats = Statistics.of(values);

    assertEquals(100, stats.count());
    assertEquals(50.5, stats.mean(), DELTA);
    assertEquals(50.5, stats.median(), DELTA);
    assertEquals(95.0, stats.p95(), DELTA);
    assertEquals(100.0, stats.max(), DELTA);
  }

  @Test
  void oddCountHasMiddleValueAsMedian() {
    final Statistics stats = Statistics.of(List.of(7.0, 1.0, 3.0));

    assertEquals(3.0, stats.median(), DELTA);
    assertEquals(7.0, stats.p95(), DELTA);
    assertEquals(11.0 / 3, stats.mean(), DELTA);
  }

  @Test
  void oneValueIsEverything() {
    final Statistics stats = Statistics.of(List.of(4200.0));

    assertEquals(new Statistics(1, 4200, 4200, 4200, 4200), stats);
  }

  @Test
  void noValuesGiveZeros() {
    assertEquals(Statistics.EMPTY, Statistics.of(List.of()));
    assertEquals(0, Statistics.EMPTY.count());
  }

  @Test
  void p95OfTwentyValuesIsTheNineteenth() {
    final List<Double> values = new ArrayList<>();
    for (int i = 1; i <= 20; i++) {
      values.add(i * 10.0);
    }

    assertEquals(190.0, Statistics.of(values).p95(), DELTA);
  }
}
