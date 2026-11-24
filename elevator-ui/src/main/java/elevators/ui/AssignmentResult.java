package elevators.ui;

import java.util.Optional;

/**
 * The answer of the assignment service about one request: its code, its
 * status and, once assigned, the letter of the elevator to take.
 *
 * <p>Built only through {@link #assigned} and {@link #waiting}, so an
 * assigned result always has an elevator and a waiting one never has.
 */
public final class AssignmentResult {

  private final String requestId;

  private final AssignmentStatus status;

  /** The elevator letter, or null while the request is waiting. */
  private final String elevator;

  private AssignmentResult(final String id,
                           final AssignmentStatus requestStatus,
                           final String elevatorLetter) {
    this.requestId = id;
    this.status = requestStatus;
    this.elevator = elevatorLetter;
  }

  /**
   * Creates the result of a request that has an elevator.
   *
   * @param requestId The code the service gave the request.
   * @param elevator The identifier letter of the assigned elevator.
   * @return An assigned result.
   * @throws IllegalArgumentException If either value is missing or blank.
   */
  public static AssignmentResult assigned(final String requestId,
                                          final String elevator) {
    return new AssignmentResult(requireText(requestId, "Request code"),
        AssignmentStatus.ASSIGNED, requireText(elevator, "Elevator"));
  }

  /**
   * Creates the result of a request that is waiting for an elevator.
   *
   * @param requestId The code the service gave the request.
   * @return A waiting result, with no elevator.
   * @throws IllegalArgumentException If the code is missing or blank.
   */
  public static AssignmentResult waiting(final String requestId) {
    return new AssignmentResult(requireText(requestId, "Request code"),
        AssignmentStatus.WAITING, null);
  }

  /**
   * Returns the code of the request, used to ask for its status later.
   *
   * @return The request code, e.g. {@code R-000001}.
   */
  public String getRequestId() {
    return requestId;
  }

  /**
   * Returns whether the request has an elevator or is still waiting.
   *
   * @return The status of the request.
   */
  public AssignmentStatus getStatus() {
    return status;
  }

  /**
   * Tells whether an elevator has been assigned.
   *
   * @return True if the status is {@link AssignmentStatus#ASSIGNED}.
   */
  public boolean isAssigned() {
    return status == AssignmentStatus.ASSIGNED;
  }

  /**
   * Returns the assigned elevator, if there is one yet.
   *
   * @return The elevator letter, or empty while the request is waiting.
   */
  public Optional<String> getElevator() {
    return Optional.ofNullable(elevator);
  }

  private static String requireText(final String value,
                                    final String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank.");
    }
    return value;
  }
}
