package evaluation.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import evaluation.model.PassengerRequest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ScenarioGeneratorTest {

  private static final int FLOORS = 10;

  /** The passengers as text, to compare two scenarios. */
  private static List<String> describe(final List<PassengerRequest> list) {
    final List<String> lines = new ArrayList<>();
    for (final PassengerRequest p : list) {
      lines.add(p.getRequestId() + " " + p.getSubmitTimeMs() + " "
          + p.getStartFloor() + "->" + p.getDestinationFloor());
    }
    return lines;
  }

  @ParameterizedTest
  @EnumSource(TrafficProfile.class)
  void sameSeedGivesSameScenario(final TrafficProfile profile) {
    final List<PassengerRequest> first =
        ScenarioGenerator.generate(profile, FLOORS, 50, 2000, 42);
    final List<PassengerRequest> second =
        ScenarioGenerator.generate(profile, FLOORS, 50, 2000, 42);

    assertEquals(describe(first), describe(second));
  }

  @Test
  void otherSeedGivesOtherScenario() {
    final List<PassengerRequest> first = ScenarioGenerator.generate(
        TrafficProfile.RANDOM, FLOORS, 50, 2000, 42);
    final List<PassengerRequest> second = ScenarioGenerator.generate(
        TrafficProfile.RANDOM, FLOORS, 50, 2000, 43);

    assertNotEquals(describe(first), describe(second));
  }

  @Test
  void morningStartsAtGroundFloorAndGoesUp() {
    for (final PassengerRequest p : ScenarioGenerator.generate(
        TrafficProfile.MORNING, FLOORS, 200, 1000, 7)) {
      assertEquals(0, p.getStartFloor());
      assertTrue(p.getDestinationFloor() >= 1
          && p.getDestinationFloor() < FLOORS);
    }
  }

  @Test
  void eveningGoesDownToGroundFloor() {
    for (final PassengerRequest p : ScenarioGenerator.generate(
        TrafficProfile.EVENING, FLOORS, 200, 1000, 7)) {
      assertEquals(0, p.getDestinationFloor());
      assertTrue(p.getStartFloor() >= 1 && p.getStartFloor() < FLOORS);
    }
  }

  @Test
  void randomUsesEveryFloorAndNeverTheSameTwice() {
    final boolean[] seenStart = new boolean[FLOORS];
    final boolean[] seenDestination = new boolean[FLOORS];
    for (final PassengerRequest p : ScenarioGenerator.generate(
        TrafficProfile.RANDOM, FLOORS, 500, 1000, 7)) {
      assertNotEquals(p.getStartFloor(), p.getDestinationFloor());
      seenStart[p.getStartFloor()] = true;
      seenDestination[p.getDestinationFloor()] = true;
    }
    for (int floor = 0; floor < FLOORS; floor++) {
      assertTrue(seenStart[floor], "start " + floor);
      assertTrue(seenDestination[floor], "destination " + floor);
    }
  }

  @Test
  void passengersArriveAtTheIntervalWithNames() {
    final List<PassengerRequest> list = ScenarioGenerator.generate(
        TrafficProfile.RANDOM, 3, 3, 2500, 1);

    assertEquals(List.of("P001", "P002", "P003"), List.of(
        list.get(0).getRequestId(), list.get(1).getRequestId(),
        list.get(2).getRequestId()));
    assertEquals(0, list.get(0).getSubmitTimeMs());
    assertEquals(2500, list.get(1).getSubmitTimeMs());
    assertEquals(5000, list.get(2).getSubmitTimeMs());
  }

  @Test
  void valuesOutOfRangeAreRejected() {
    assertThrows(IllegalArgumentException.class, () ->
        ScenarioGenerator.generate(TrafficProfile.RANDOM, 2, 5, 1000, 1));
    assertThrows(IllegalArgumentException.class, () ->
        ScenarioGenerator.generate(TrafficProfile.RANDOM, 201, 5, 1000, 1));
    assertThrows(IllegalArgumentException.class, () ->
        ScenarioGenerator.generate(TrafficProfile.RANDOM, 10, 0, 1000, 1));
    assertThrows(IllegalArgumentException.class, () ->
        ScenarioGenerator.generate(TrafficProfile.RANDOM, 10, 5, -1, 1));
    assertThrows(IllegalArgumentException.class, () ->
        ScenarioGenerator.generate(null, 10, 5, 1000, 1));
  }

  @Test
  void profilesHaveCommandLineNames() {
    assertEquals(TrafficProfile.MORNING,
        TrafficProfile.fromCliName("morning"));
    assertEquals(TrafficProfile.EVENING,
        TrafficProfile.fromCliName("EVENING"));
    assertEquals("random", TrafficProfile.RANDOM.cliName());
    assertNull(TrafficProfile.fromCliName("night"));
  }
}
