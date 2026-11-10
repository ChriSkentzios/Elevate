package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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

    private static Main.CommandLineOptions parse(final String... args) {
        return Main.CommandLineOptions.parse(args);
    }

    private static void assertRejected(final String... args) {
        assertThrows(IllegalArgumentException.class, () -> parse(args));
    }
}
