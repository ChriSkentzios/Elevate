package elevators.ui;

import java.io.IOException;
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
 * <p>It can also be set up to fail one call, with
 * {@link #failOnRequest} or {@link #failOnStatusCheck}, as a REST client
 * would when the central system is down. A failed call changes nothing:
 * it uses no request code and does not count as a status check.
 *
 * <p>Not thread-safe: one console uses one instance.
 */
public final class MockAssignmentService implements AssignmentService {

  private static final char FIRST_ELEVATOR_LETTER = 'A';

  private static final String REQUEST_ID_FORMAT = "R-%06d";

  /** Marks a failure as not set up. */
  private static final int NEVER = 0;

  private final int elevatorCount;

  /** On which status check a request is assigned; 0 means at once. */
  private final int checksUntilAssigned;

  private int nextElevatorIndex;

  private int nextRequestNumber;

  /** Which call of requestElevator fails, counting from 1; or NEVER. */
  private int failingRequestCall = NEVER;

  /** The first call of checkStatus that fails, counting from 1; or NEVER. */
  private int failingStatusCheckCall = NEVER;

  /** How many calls of checkStatus fail, from the first that fails. */
  private int failingStatusCheckCount;

  private int requestCalls;

  private int statusCheckCalls;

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

  /**
   * Makes one call of {@link #requestElevator} fail as if the central
   * system did not answer.
   *
   * @param call Which call fails, counting from 1.
   * @return This service, so the setting can follow the constructor.
   * @throws IllegalArgumentException If call is less than 1.
   */
  public MockAssignmentService failOnRequest(final int call) {
    failingRequestCall = requirePositive(call);
    return this;
  }

  /**
   * Makes one call of {@link #checkStatus} fail as if the central system
   * did not answer. Calls are counted over all requests.
   *
   * @param call Which call fails, counting from 1.
   * @return This service, so the setting can follow the constructor.
   * @throws IllegalArgumentException If call is less than 1.
   */
  public MockAssignmentService failOnStatusCheck(final int call) {
    return failOnStatusChecks(call, 1);
  }

  /**
   * Makes calls of {@link #checkStatus} in a row fail as if the central
   * system did not answer. Calls are counted over all requests.
   *
   * @param firstCall Which call fails first, counting from 1.
   * @param count How many calls in a row fail, at least 1.
   * @return This service, so the setting can follow the constructor.
   * @throws IllegalArgumentException If firstCall or count is less than 1.
   */
  public MockAssignmentService failOnStatusChecks(final int firstCall,
                                                  final int count) {
    failingStatusCheckCall = requirePositive(firstCall);
    failingStatusCheckCount = requirePositive(count);
    return this;
  }

  /**
   * Submits a request, or fails if this is the call set up to fail.
   *
   * @param request The validated origin and destination.
   * @return The request's code and either its elevator or the waiting
   *     status.
   * @throws ServiceUnavailableException If this call is set up to fail.
   * @throws ElevatorRequestException If no request is given.
   */
  @Override
  public AssignmentResult requestElevator(final AssignmentRequest request)
          throws ElevatorRequestException {
    if (request == null) {
      throw new ElevatorRequestException("No request was provided.");
    }
    requestCalls++;
    if (requestCalls == failingRequestCall) {
      throw simulatedFailure();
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

  /**
   * Reports a request's status, or fails if this is the call set up to
   * fail.
   *
   * @param requestId The code returned by {@link #requestElevator}.
   * @return The request's current status and, once assigned, its
   *     elevator.
   * @throws ServiceUnavailableException If this call is set up to fail.
   * @throws ElevatorRequestException If the code is unknown.
   */
  @Override
  public AssignmentResult checkStatus(final String requestId)
          throws ElevatorRequestException {
    statusCheckCalls++;
    if (statusCheckCalls >= failingStatusCheckCall
        && statusCheckCalls - failingStatusCheckCall
            < failingStatusCheckCount) {
      throw simulatedFailure();
    }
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

  /**
   * Builds the exception a REST client would throw when the central
   * system cannot be reached: the service failure, with the I/O failure
   * as its cause.
   */
  private static ServiceUnavailableException simulatedFailure() {
    return new ServiceUnavailableException(
        "The central system did not answer (simulated).",
        new IOException("Connection refused (simulated)."));
  }

  private static int requirePositive(final int call) {
    if (call < 1) {
      throw new IllegalArgumentException(
          "Calls are counted from 1, was " + call + ".");
    }
    return call;
  }
}
