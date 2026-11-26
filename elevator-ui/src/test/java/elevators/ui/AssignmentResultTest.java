package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class AssignmentResultTest {

  @Test
  void assignedResultCarriesCodeAndElevator() {
    final AssignmentResult result =
        AssignmentResult.assigned("R-000001", "B");
    assertEquals("R-000001", result.getRequestId());
    assertEquals(AssignmentStatus.ASSIGNED, result.getStatus());
    assertTrue(result.isAssigned());
    assertEquals(Optional.of("B"), result.getElevator());
  }

  @Test
  void waitingResultCarriesCodeButNoElevator() {
    final AssignmentResult result = AssignmentResult.waiting("R-000002");
    assertEquals("R-000002", result.getRequestId());
    assertEquals(AssignmentStatus.WAITING, result.getStatus());
    assertFalse(result.isAssigned());
    assertEquals(Optional.empty(), result.getElevator());
  }

  @Test
  void missingRequestCodeIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> AssignmentResult.waiting(null));
  }

  @Test
  void blankRequestCodeIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> AssignmentResult.assigned("  ", "A"));
  }

  @Test
  void assignedResultWithoutElevatorIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> AssignmentResult.assigned("R-000001", null));
  }
}
