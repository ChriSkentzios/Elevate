package elevators.ui;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Stand-in for the central control system while the REST contract is being
 * agreed. Hands out elevators in rotation (A, B, A, ...) so the interface
 * can be developed and tested on its own.
 *
 * <p>Requests get the codes R-000001, R-000002, ... in order. By default
 * every request is assigned at once. It can instead be set up so that
 * every request is first answered as waiting and is assigned on a fixed
 * status check; the elevator letter is taken from the rotation at that
 * moment. Nothing is random, so the tests can predict every answer.
 *
 * <p>Not thread-safe: one console uses one instance.
 */
public final class MockAssignmentService implements AssignmentService {

  private static final char FIRST_ELEVATOR_LETTER = 'A';

  private static final String REQUEST_ID_FORMAT = "R-%06d";

  private final int elevatorCount;

  /** On which status check a request is assigned; 0 means at once. */
  private final int checksUntilAssigned;

  private int nextElevatorIndex;

  private int nextRequestNumber;

  /** Status checks still needed, per waiting request code. */
  private final Map<String, Integer> remainingChecks = new HashMap<>();

  /** Elevator letter, per assigned request code. */
  private final Map<String, String> assignedElevators = new HashMap<>();

  /**
   * Creates a service that assigns every request at once.
   *
   * @param numberOfElevators How many elevators to rotate between.
   * @throws IllegalArgumentException If there is no elevator.
   */
  public MockAssignmentService(final int numberOfElevators) {
    this(numberOfElevators, 0);
  }

  /**
   * Creates a service that keeps every request waiting until it has been
   * checked a given number of times.
   *
   * @param numberOfElevators How many elevators to rotate between.
   * @param statusChecksUntilAssigned On which status check a request is
   *     assigned: with 3, the first two checks answer waiting and the
   *     third assigns an elevator. 0 assigns every request at once.
   * @throws IllegalArgumentException If there is no elevator or the
   *     number of checks is negative.
   */
  public MockAssignmentService(final int numberOfElevators,
                               final int statusChecksUntilAssigned) {
    if (numberOfElevators < 1) {
      throw new IllegalArgumentException(
          "Need at least one elevator, was " + numberOfElevators + ".");
    }
    if (statusChecksUntilAssigned < 0) {
      throw new IllegalArgumentException(
          "Status checks until assigned cannot be negative, was "
          + statusChecksUntilAssigned + ".");
    }
    this.elevatorCount = numberOfElevators;
    this.checksUntilAssigned = statusChecksUntilAssigned;
    this.nextElevatorIndex = 0;
    this.nextRequestNumber = 1;
  }

  @Override
  public AssignmentResult requestElevator(final AssignmentRequest request)
          throws ElevatorRequestException {
    if (request == null) {
      throw new ElevatorRequestException("No request was provided.");
    }
    // Locale.ROOT: always ASCII digits, whatever the machine's language.
    final String requestId =
        String.format(Locale.ROOT, REQUEST_ID_FORMAT, nextRequestNumber);
    nextRequestNumber++;
    if (checksUntilAssigned == 0) {
      return assign(requestId);
    }
    remainingChecks.put(requestId, checksUntilAssigned);
    return AssignmentResult.waiting(requestId);
  }

  @Override
  public AssignmentResult checkStatus(final String requestId)
          throws ElevatorRequestException {
    final String elevator = assignedElevators.get(requestId);
    if (elevator != null) {
      return AssignmentResult.assigned(requestId, elevator);
    }
    final Integer remaining = remainingChecks.get(requestId);
    if (remaining == null) {
      throw new ElevatorRequestException(
          "The elevator system does not know this request.");
    }
    if (remaining > 1) {
      remainingChecks.put(requestId, remaining - 1);
      return AssignmentResult.waiting(requestId);
    }
    remainingChecks.remove(requestId);
    return assign(requestId);
  }

  private AssignmentResult assign(final String requestId) {
    final String letter = String.valueOf(
        (char) (FIRST_ELEVATOR_LETTER + nextElevatorIndex));
    nextElevatorIndex = (nextElevatorIndex + 1) % elevatorCount;
    assignedElevators.put(requestId, letter);
    return AssignmentResult.assigned(requestId, letter);
  }
}
