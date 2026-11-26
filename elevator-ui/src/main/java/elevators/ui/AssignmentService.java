package elevators.ui;

/**
 * Supplies an elevator assignment for a request. The console depends only
 * on this interface, so the simulated implementation can be replaced by a
 * REST client without touching the interface code.
 *
 * <p>Every request gets a code. If no elevator is free, the request is
 * answered as waiting and the caller asks again later with that code.
 */
public interface AssignmentService {

  /**
   * Submits a request for an elevator.
   *
   * @param request The validated origin and destination.
   * @return The request's code and either the assigned elevator or the
   *     waiting status.
   * @throws ServiceUnavailableException If the service cannot be reached
   *     or does not answer.
   * @throws ElevatorRequestException If the request cannot be served.
   */
  AssignmentResult requestElevator(AssignmentRequest request)
          throws ElevatorRequestException;

  /**
   * Asks where an earlier request stands now.
   *
   * @param requestId The code returned by {@link #requestElevator}.
   * @return The request's current status and, once assigned, its
   *     elevator.
   * @throws ServiceUnavailableException If the service cannot be reached
   *     or does not answer.
   * @throws ElevatorRequestException If the code is unknown.
   */
  AssignmentResult checkStatus(String requestId)
          throws ElevatorRequestException;
}
