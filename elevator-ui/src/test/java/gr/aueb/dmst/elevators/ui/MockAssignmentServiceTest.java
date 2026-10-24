package gr.aueb.dmst.elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MockAssignmentServiceTest {

    private final BuildingConfiguration building =
        new BuildingConfiguration(0, 4);

    private AssignmentRequest request(final int from, final int to)
            throws ElevatorRequestException {
        return AssignmentRequest.of(from, to, building);
    }

    @Test
    void twoElevatorsAreAssignedInRotation()
            throws ElevatorRequestException {
        final MockAssignmentService service = new MockAssignmentService(2);
        assertEquals("A", service.requestElevator(request(0, 2)));
        assertEquals("B", service.requestElevator(request(0, 1)));
        assertEquals("A", service.requestElevator(request(2, 0)));
        assertEquals("B", service.requestElevator(request(1, 0)));
    }

    @Test
    void nullRequestIsRejected() {
        final MockAssignmentService service = new MockAssignmentService(2);
        assertThrows(ElevatorRequestException.class,
            () -> service.requestElevator(null));
    }

    @Test
    void elevatorCountBelowOneIsRejected() {
        assertThrows(IllegalArgumentException.class,
            () -> new MockAssignmentService(0));
    }
}
