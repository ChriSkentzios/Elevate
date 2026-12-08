package evaluation.scenario;

import evaluation.model.PassengerRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Makes the passengers of a scenario from a traffic profile and a seed.
 *
 * <p>The same profile, building, number of passengers, interval and seed
 * always give exactly the same passengers, so that a run can be repeated,
 * e.g. before and after a change to the dispatch algorithm.
 *
 * <p>Passengers arrive one every {@code intervalMs}, the first at time 0,
 * and are named {@code P001}, {@code P002}, and so on.
 */
public final class ScenarioGenerator {

  /** The ground floor, where the morning starts and the evening ends. */
  public static final int GROUND_FLOOR = 0;

  /** Fewest floors in a building, as the course requires. */
  public static final int MIN_FLOORS = 3;

  /** Most floors in a building, as the course requires. */
  public static final int MAX_FLOORS = 200;

  private ScenarioGenerator() {
  }

  /**
   * Makes the passengers of a scenario.
   *
   * @param profile Where the passengers come from and go to.
   * @param floors The number of floors, 0 to floors - 1.
   * @param passengers How many passengers, at least 1.
   * @param intervalMs Time between two arrivals, in ms, at least 0.
   * @param seed The seed of the random choices.
   * @return The passengers, in order of arrival.
   * @throws IllegalArgumentException If a value is out of range.
   */
  public static List<PassengerRequest> generate(final TrafficProfile profile,
                                                final int floors,
                                                final int passengers,
                                                final long intervalMs,
                                                final long seed) {
    if (profile == null) {
      throw new IllegalArgumentException("Profile must be given");
    }
    if (floors < MIN_FLOORS || floors > MAX_FLOORS) {
      throw new IllegalArgumentException("Floors must be between "
          + MIN_FLOORS + " and " + MAX_FLOORS + ", got " + floors);
    }
    if (passengers < 1) {
      throw new IllegalArgumentException(
          "At least one passenger is needed, got " + passengers);
    }
    if (intervalMs < 0) {
      throw new IllegalArgumentException(
          "Interval cannot be negative, got " + intervalMs);
    }

    final Random random = new Random(seed);
    final List<PassengerRequest> result = new ArrayList<>(passengers);
    for (int i = 0; i < passengers; i++) {
      final int start;
      final int destination;
      switch (profile) {
        case MORNING -> {
          start = GROUND_FLOOR;
          destination = aboveGround(random, floors);
        }
        case EVENING -> {
          start = aboveGround(random, floors);
          destination = GROUND_FLOOR;
        }
        default -> {
          start = random.nextInt(floors);
          // One of the other floors-1 floors, each equally likely.
          final int other = random.nextInt(floors - 1);
          destination = (other >= start) ? other + 1 : other;
        }
      }
      result.add(new PassengerRequest(passengerId(i + 1), i * intervalMs,
          start, destination));
    }
    return result;
  }

  /**
   * The name of the n-th passenger of a scenario.
   *
   * @param number The passenger's number, from 1.
   * @return E.g. {@code P007}.
   */
  public static String passengerId(final int number) {
    return String.format(Locale.ROOT, "P%03d", number);
  }

  private static int aboveGround(final Random random, final int floors) {
    return 1 + random.nextInt(floors - 1);
  }
}
