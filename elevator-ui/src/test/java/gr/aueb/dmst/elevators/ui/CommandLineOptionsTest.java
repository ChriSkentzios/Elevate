package gr.aueb.dmst.elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
