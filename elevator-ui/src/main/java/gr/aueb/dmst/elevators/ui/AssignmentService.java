package gr.aueb.dmst.elevators.ui;

/**
 * Supplies an elevator assignment for a request. The console depends only
 * on this interface, so the simulated implementation can be replaced by a
 * REST client without touching the interface code.
 */
public interface AssignmentService {

    /**
     * @param request The validated origin and destination.
     * @return The identifier letter of the assigned elevator.
     * @throws ElevatorRequestException If no elevator can be assigned.
     */
    String requestElevator(AssignmentRequest request)
            throws ElevatorRequestException;
}
