package gr.aueb.dmst.elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssignmentRequestTest {

    private BuildingConfiguration building;

    @BeforeEach
    void setUp() {
        building = new BuildingConfiguration(0, 4);
    }

    @Test
    void validRequestKeepsItsFloors() throws ElevatorRequestException {
        final AssignmentRequest request =
            AssignmentRequest.of(0, 3, building);
        assertEquals(0, request.getOriginFloor());
        assertEquals(3, request.getDestinationFloor());
    }

    @Test
    void sameOriginAndDestinationIsRejected() {
        final ElevatorRequestException thrown = assertThrows(
            ElevatorRequestException.class,
            () -> AssignmentRequest.of(1, 1, building));
        assertEquals("You are already on floor 1.", thrown.getMessage());
    }

    @Test
    void destinationOutOfRangeIsRejected() {
        assertThrows(ElevatorRequestException.class,
            () -> AssignmentRequest.of(0, 9, building));
    }

    @Test
    void originOutOfRangeIsRejected() {
        assertThrows(ElevatorRequestException.class,
            () -> AssignmentRequest.of(-1, 2, building));
    }
}
