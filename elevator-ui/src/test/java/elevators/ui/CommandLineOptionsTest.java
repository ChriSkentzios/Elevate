package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CommandLineOptionsTest {

  @Test
  void defaultsGiveFloorsZeroToTwoAndTwoElevators() {
    final Main.CommandLineOptions options =
        Main.CommandLineOptions.parse(new String[0]);
    final BuildingConfiguration building =
        new BuildingConfiguration(0, options.getFloorCount());
    assertEquals(0, options.getInstallationFloor());
    assertEquals(2, building.getHighestFloor());
    assertEquals(2, options.getElevatorCount());
  }

  @Test
  void floorsArgumentOverridesDefault() {
    final Main.CommandLineOptions options =
        Main.CommandLineOptions.parse(new String[] {"--floors", "5"});
    assertEquals(5, options.getFloorCount());
  }

  @Test
  void floorCountLimitsAreAccepted() {
    assertEquals(3, parse("--floors", "3").getFloorCount());
    assertEquals(200, parse("--floors", "200").getFloorCount());
  }

  @Test
  void floorCountOutsideLimitsIsRejected() {
    assertRejected("--floors", "2");
    assertRejected("--floors", "201");
  }

  @Test
  void elevatorCountLimitsAreAccepted() {
    assertEquals(2, parse("--elevators", "2").getElevatorCount());
    assertEquals(20, parse("--elevators", "20").getElevatorCount());
  }

  @Test
  void elevatorCountOutsideLimitsIsRejected() {
    assertRejected("--elevators", "1");
    assertRejected("--elevators", "21");
  }

  @Test
  void portOutsideLimitsIsRejected() {
    assertRejected("--port", "0");
    assertRejected("--port", "65536");
  }

  @Test
  void rejectionMessageNamesTheArgumentAndItsLimits() {
    final IllegalArgumentException e = assertThrows(
        IllegalArgumentException.class, () -> parse("--floors", "2"));
    assertEquals("--floors must be between 3 and 200, got 2.",
        e.getMessage());
  }

  @Test
  void portLimitsAreAccepted() {
    assertEquals(1, parse("--port", "1").getPort());
    assertEquals(65535, parse("--port", "65535").getPort());
  }

  @Test
  void hostAndPortDefaultToLocalCentralSystem() {
    final Main.CommandLineOptions options = parse();
    assertEquals("localhost", options.getHost());
    assertEquals(8080, options.getPort());
  }

  @Test
  void hostArgumentOverridesDefault() {
    assertEquals("central.example",
        parse("--host", "central.example").getHost());
  }

  @Test
  void floorArgumentSetsInstallationFloor() {
    assertEquals(2, parse("--floor", "2").getInstallationFloor());
  }

  @Test
  void laterArgumentOverridesEarlierOne() {
    assertEquals(7,
        parse("--floors", "5", "--floors", "7").getFloorCount());
  }

  @Test
  void unknownArgumentIsRejectedByName() {
    final IllegalArgumentException e = assertThrows(
        IllegalArgumentException.class, () -> parse("--speed"));
    assertEquals("Unknown argument: --speed", e.getMessage());
  }

  @Test
  void argumentWithoutValueIsRejectedByName() {
    final IllegalArgumentException e = assertThrows(
        IllegalArgumentException.class, () -> parse("--host"));
    assertEquals("Missing value after --host.", e.getMessage());
  }

  @Test
  void nonNumericValueIsRejectedWithTheTextGiven() {
    final IllegalArgumentException e = assertThrows(
        IllegalArgumentException.class, () -> parse("--port", "http"));
    assertEquals("--port expects a whole number, got \"http\".",
        e.getMessage());
  }

  @Test
  void restServiceIsUsedUnlessMockIsGiven() {
    assertFalse(parse().isMock());
  }

  @Test
  void mockArgumentSelectsTheSimulatedServiceAndTakesNoValue() {
    final Main.CommandLineOptions options =
        parse("--mock", "--floors", "5");
    assertTrue(options.isMock());
    assertEquals(5, options.getFloorCount());
  }

  @Test
  void consoleIsUsedUnlessGuiIsGiven() {
    assertFalse(parse().isGui());
  }

  @Test
  void guiArgumentSelectsTheWindowAndTakesNoValue() {
    final Main.CommandLineOptions options =
        parse("--gui", "--floors", "5", "--mock");
    assertTrue(options.isGui());
    assertTrue(options.isMock());
    assertEquals(5, options.getFloorCount());
  }

  @Test
  void usageListsTheGuiArgument() {
    final String usage = Main.CommandLineOptions.usage();
    assertTrue(usage.contains(" [--gui] "), usage);
  }

  @Test
  void usageListsTheMockArgument() {
    final String usage = Main.CommandLineOptions.usage();
    assertTrue(usage.endsWith(" [--mock]"), usage);
  }

  @Test
  void usageListsEveryArgument() {
    final String usage = Main.CommandLineOptions.usage();
    for (final String flag : new String[] {
        "--floor", "--host", "--port", "--floors", "--elevators"}) {
      assertTrue(usage.contains("[" + flag + " "), usage);
    }
  }

  private static Main.CommandLineOptions parse(final String... args) {
    return Main.CommandLineOptions.parse(args);
  }

  private static void assertRejected(final String... args) {
    assertThrows(IllegalArgumentException.class, () -> parse(args));
  }
}
