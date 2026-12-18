package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MockAssignmentServiceTest {

  private final BuildingConfiguration building =
      new BuildingConfiguration(0, 3);

  private AssignmentRequest request(final int from, final int to)
          throws ElevatorRequestException {
    return AssignmentRequest.of(from, to, building);
  }

  private static String elevatorOf(final AssignmentResult result) {
    return result.getElevator().orElseThrow();
  }

  @Test
  void twoElevatorsAreAssignedInRotation()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2);
    assertEquals("A", elevatorOf(service.requestElevator(request(0, 2))));
    assertEquals("B", elevatorOf(service.requestElevator(request(0, 1))));
    assertEquals("A", elevatorOf(service.requestElevator(request(2, 0))));
    assertEquals("B", elevatorOf(service.requestElevator(request(1, 0))));
  }

  @Test
  void defaultServiceAssignsEveryRequestAtOnce()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2);
    for (int i = 0; i < 3; i++) {
      assertTrue(service.requestElevator(request(0, 2)).isAssigned());
    }
  }

  @Test
  void requestCodesAreNumberedFromOneInOrder()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2);
    assertEquals("R-000001",
        service.requestElevator(request(0, 2)).getRequestId());
    assertEquals("R-000002",
        service.requestElevator(request(0, 1)).getRequestId());
    assertEquals("R-000003",
        service.requestElevator(request(2, 0)).getRequestId());
  }

  @Test
  void waitingRequestsAreNumberedTheSameWay()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2, 3);
    assertEquals("R-000001",
        service.requestElevator(request(0, 2)).getRequestId());
    assertEquals("R-000002",
        service.requestElevator(request(0, 1)).getRequestId());
  }

  @Test
  void waitingServiceAnswersWaitingWithoutElevator()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2, 3);
    final AssignmentResult result = service.requestElevator(request(0, 2));
    assertEquals(AssignmentStatus.WAITING, result.getStatus());
    assertEquals(Optional.empty(), result.getElevator());
  }

  @Test
  void waitingRequestIsAssignedOnTheConfiguredStatusCheck()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2, 3);
    final String id = service.requestElevator(request(0, 2)).getRequestId();
    assertFalse(service.checkStatus(id).isAssigned());
    assertFalse(service.checkStatus(id).isAssigned());
    final AssignmentResult third = service.checkStatus(id);
    assertTrue(third.isAssigned());
    assertEquals(id, third.getRequestId());
    assertEquals("A", elevatorOf(third));
  }

  @Test
  void assignedRequestKeepsItsElevatorOnLaterChecks()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2, 1);
    final String id = service.requestElevator(request(0, 2)).getRequestId();
    assertEquals("A", elevatorOf(service.checkStatus(id)));
    assertEquals("A", elevatorOf(service.checkStatus(id)));
  }

  @Test
  void statusOfRequestAssignedAtOnceIsAssigned()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2);
    final AssignmentResult first = service.requestElevator(request(0, 2));
    assertEquals("A", elevatorOf(service.checkStatus(first.getRequestId())));
  }

  @Test
  void waitingRequestsTakeElevatorsInTheOrderTheyAreAssigned()
          throws ElevatorRequestException {
    final MockAssignmentService service = new MockAssignmentService(2, 1);
    final String first =
        service.requestElevator(request(0, 2)).getRequestId();
    final String second =
        service.requestElevator(request(0, 1)).getRequestId();
    assertEquals("A", elevatorOf(service.checkStatus(second)));
    assertEquals("B", elevatorOf(service.checkStatus(first)));
  }

  @Test
  void requestSetUpToFailThrowsServiceFailureWithCause()
          throws ElevatorRequestException {
    final MockAssignmentService service =
        new MockAssignmentService(2).failOnRequest(2);
    assertTrue(service.requestElevator(request(0, 2)).isAssigned());
    final ServiceUnavailableException thrown = assertThrows(
        ServiceUnavailableException.class,
        () -> service.requestElevator(request(0, 1)));
    assertInstanceOf(IOException.class, thrown.getCause());
  }

  @Test
  void requestsAfterTheFailedOneAreServedAndNumberedOn()
          throws ElevatorRequestException {
    final MockAssignmentService service =
        new MockAssignmentService(2).failOnRequest(1);
    assertThrows(ServiceUnavailableException.class,
        () -> service.requestElevator(request(0, 2)));
    final AssignmentResult next = service.requestElevator(request(0, 2));
    assertEquals("R-000001", next.getRequestId());
    assertEquals("A", elevatorOf(next));
  }

  @Test
  void statusCheckSetUpToFailThrowsServiceFailureWithCause()
          throws ElevatorRequestException {
    final MockAssignmentService service =
        new MockAssignmentService(2, 3).failOnStatusCheck(2);
    final String id = service.requestElevator(request(0, 2)).getRequestId();
    assertFalse(service.checkStatus(id).isAssigned());
    final ServiceUnavailableException thrown = assertThrows(
        ServiceUnavailableException.class, () -> service.checkStatus(id));
    assertInstanceOf(IOException.class, thrown.getCause());
  }

  @Test
  void failedStatusCheckDoesNotCountTowardsAssignment()
          throws ElevatorRequestException {
    final MockAssignmentService service =
        new MockAssignmentService(2, 2).failOnStatusCheck(1);
    final String id = service.requestElevator(request(0, 2)).getRequestId();
    assertThrows(ServiceUnavailableException.class,
        () -> service.checkStatus(id));
    assertFalse(service.checkStatus(id).isAssigned());
    assertEquals("A", elevatorOf(service.checkStatus(id)));
  }

  @Test
  void statusChecksSetUpToFailInSequenceAllFail()
          throws ElevatorRequestException {
    final MockAssignmentService service =
        new MockAssignmentService(2, 1).failOnStatusChecks(1, 2);
    final String id = service.requestElevator(request(0, 2)).getRequestId();
    assertThrows(ServiceUnavailableException.class,
        () -> service.checkStatus(id));
    assertThrows(ServiceUnavailableException.class,
        () -> service.checkStatus(id));
    assertEquals("A", elevatorOf(service.checkStatus(id)));
  }

  @Test
  void failingCallCountStartsFromOne() {
    final MockAssignmentService service = new MockAssignmentService(2);
    assertThrows(IllegalArgumentException.class,
        () -> service.failOnStatusChecks(1, 0));
  }

  @Test
  void failingCallNumbersStartFromOne() {
    final MockAssignmentService service = new MockAssignmentService(2);
    assertThrows(IllegalArgumentException.class,
        () -> service.failOnRequest(0));
    assertThrows(IllegalArgumentException.class,
        () -> service.failOnStatusCheck(0));
  }

  @Test
  void unknownRequestCodeIsRejected() {
    final MockAssignmentService service = new MockAssignmentService(2);
    assertThrows(ElevatorRequestException.class,
        () -> service.checkStatus("R-999999"));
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

  @Test
  void negativeStatusCheckCountIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> new MockAssignmentService(2, -1));
  }
}
