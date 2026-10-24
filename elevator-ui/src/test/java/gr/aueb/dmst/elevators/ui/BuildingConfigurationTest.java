package gr.aueb.dmst.elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BuildingConfigurationTest {

    private static final int GROUND = 0;

    private static final int THREE_FLOORS = 3;

    @Test
    void groundAndTopFloorsFollowFromCount() {
        final BuildingConfiguration building =
            new BuildingConfiguration(GROUND, THREE_FLOORS);
        assertEquals(0, building.getLowestFloor());
        assertEquals(2, building.getHighestFloor());
    }

    @Test
    void floorsInsideRangeAreValid() {
        final BuildingConfiguration building =
            new BuildingConfiguration(GROUND, THREE_FLOORS);
        assertTrue(building.isValidFloor(0));
        assertTrue(building.isValidFloor(1));
        assertTrue(building.isValidFloor(2));
    }

    @Test
    void floorsOutsideRangeAreInvalid() {
        final BuildingConfiguration building =
            new BuildingConfiguration(GROUND, THREE_FLOORS);
        assertFalse(building.isValidFloor(-1));
        assertFalse(building.isValidFloor(3));
    }

    @Test
    void checkFloorThrowsForOutOfRange() {
        final BuildingConfiguration building =
            new BuildingConfiguration(GROUND, THREE_FLOORS);
        assertThrows(ElevatorRequestException.class,
            () -> building.checkFloor(5));
    }

    @Test
    void floorCountBelowMinimumIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new BuildingConfiguration(GROUND, 2));
    }

    @Test
    void floorCountAboveMaximumIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new BuildingConfiguration(GROUND, 201));
    }
}
