package elevators.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.time.Duration;

/**
 * The text dialogue with the user at one installation floor: read a
 * destination, ask for an elevator, show the result.
 *
 * <p>If no elevator is free, the user is asked to wait and the status of
 * the request is checked every {@link #STATUS_CHECK_INTERVAL} for as long
 * as it takes, until an elevator is assigned. The interface does not give
 * up on its own: the request stays queued in the central system, which
 * decides whether a request is ever cancelled. No new input is read
 * meanwhile, because the same user is still at the screen.
 *
 * <p>If the service does not answer, while requesting or while waiting,
 * the user is told to try again and the dialogue goes on.
 *
 * <p>The streams and the {@link Sleeper} are passed in rather than taken
 * from {@code System} and {@link Thread}, so the dialogue can be driven by
 * in-memory streams and without real waiting in the unit tests.
 */
public final class ConsoleUserInterface {

  /** How long to wait between two status checks of a waiting request. */
  static final Duration STATUS_CHECK_INTERVAL = Duration.ofSeconds(2);

  /**
   * How many status checks in a row may go unanswered before the user is
   * told that the system is not responding. The request is still known to
   * the central system, so a short break in the connection should not make
   * the user ask again and get a second elevator.
   */
  static final int MAX_FAILED_STATUS_CHECKS = 3;

  private static final String WAIT_MESSAGE =
      "  No elevator is free right now. Please wait...";

  private static final String NOT_RESPONDING_MESSAGE =
      "  The elevator system is not responding. Please try again.";

  private final int installationFloor;

  private final BuildingConfiguration building;

  private final AssignmentService assignmentService;

  private final BufferedReader input;

  private final PrintStream output;

  private final Sleeper sleeper;

  /**
   * Creates the dialogue for one installation floor.
   *
   * @param floor The installation floor of this interface.
   * @param buildingConfig The building's floor bounds.
   * @param service The service that assigns elevators.
   * @param inputReader Where user input is read from.
   * @param outputStream Where prompts and results are written.
   * @param pauser Used to wait between status checks of a waiting
   *     request.
   */
  public ConsoleUserInterface(final int floor,
                              final BuildingConfiguration buildingConfig,
                              final AssignmentService service,
                              final BufferedReader inputReader,
                              final PrintStream outputStream,
                              final Sleeper pauser) {
    this.installationFloor = floor;
    this.building = buildingConfig;
    this.assignmentService = service;
    this.input = inputReader;
    this.output = outputStream;
    this.sleeper = pauser;
  }

  /**
   * Run the dialogue until "quit" or end of input. Bad input is reported
   * and the loop continues.
   *
   * <p>If the thread is interrupted while a user waits for an elevator,
   * the dialogue ends as after "quit" and the thread stays interrupted.
   *
   * @throws IOException If reading the input fails.
   */
  public void run() throws IOException {
    printWelcome();
    String line;
    while ((line = readPrompt()) != null) {
      final String trimmed = line.trim();
      if (trimmed.isEmpty()) {
        continue;
      }
      if (trimmed.equalsIgnoreCase("quit")
              || trimmed.equalsIgnoreCase("exit")) {
        break;
      }
      if (!handleLine(trimmed)) {
        break;
      }
    }
    output.println("Goodbye.");
  }

  /**
   * Serves one line of input.
   *
   * @param line The trimmed, non-empty line.
   * @return False if the dialogue must end because the thread was
   *     interrupted, true otherwise.
   */
  private boolean handleLine(final String line) {
    final int destination;
    try {
      destination = parseFloor(line);
    } catch (final ElevatorRequestException e) {
      output.println("  " + e.getMessage());
      return true;
    }
    try {
      final AssignmentRequest request = AssignmentRequest.of(
          installationFloor, destination, building);
      final AssignmentResult result =
          assignmentService.requestElevator(request);
      if (result.isAssigned()) {
        printAssigned(result);
        return true;
      }
      return waitForAssignment(result.getRequestId());
    } catch (final ServiceUnavailableException e) {
      // The technical details in e are not for the user at the screen.
      output.println(NOT_RESPONDING_MESSAGE);
      return true;
    } catch (final ElevatorRequestException e) {
      output.println("  " + e.getMessage());
      return true;
    }
  }

  /**
   * Tells the user to wait and checks the request's status until it is
   * assigned, however long that takes.
   *
   * @param requestId The code of the waiting request.
   * @return False if the thread was interrupted while waiting, true
   *     after the elevator has been shown.
   * @throws ServiceUnavailableException If the service does not answer
   *     {@link #MAX_FAILED_STATUS_CHECKS} status checks in a row.
   * @throws ElevatorRequestException If a status check is refused.
   */
  private boolean waitForAssignment(final String requestId)
          throws ElevatorRequestException {
    output.println(WAIT_MESSAGE);
    AssignmentResult status;
    int failedChecks = 0;
    do {
      try {
        sleeper.sleep(STATUS_CHECK_INTERVAL);
      } catch (final InterruptedException e) {
        // Someone wants this thread to stop. Keep the interrupt visible
        // to the code that called run(), and stop waiting.
        Thread.currentThread().interrupt();
        return false;
      }
      status = checkStatusOrNull(requestId, failedChecks);
      failedChecks = status == null ? failedChecks + 1 : 0;
    } while (status == null || !status.isAssigned());
    printAssigned(status);
    return true;
  }

  /**
   * Checks a waiting request once.
   *
   * @param requestId The code of the waiting request.
   * @param failedChecks How many checks in a row have gone unanswered.
   * @return The status, or null if the service did not answer and fewer
   *     than {@link #MAX_FAILED_STATUS_CHECKS} checks have failed in a row.
   * @throws ServiceUnavailableException If this check is the last one
   *     allowed to go unanswered.
   * @throws ElevatorRequestException If the check is refused.
   */
  private AssignmentResult checkStatusOrNull(final String requestId,
                                             final int failedChecks)
          throws ElevatorRequestException {
    try {
      return assignmentService.checkStatus(requestId);
    } catch (final ServiceUnavailableException e) {
      if (failedChecks + 1 >= MAX_FAILED_STATUS_CHECKS) {
        throw e;
      }
      return null;
    }
  }

  private void printAssigned(final AssignmentResult result) {
    output.println("  Take elevator "
        + result.getElevator().orElseThrow() + ".");
  }

  /**
   * Reads a floor number typed by the user. The window uses it too, so
   * both tell the user the same.
   *
   * @param line The trimmed text typed.
   * @return The floor number.
   * @throws ElevatorRequestException If the text is not a whole number
   *     that fits an int.
   */
  static int parseFloor(final String line)
          throws ElevatorRequestException {
    try {
      return Integer.parseInt(line);
    } catch (final NumberFormatException e) {
      throw new ElevatorRequestException(
          "\"" + line + "\" is not a floor number. "
          + "Please type a whole number.");
    }
  }

  private void printWelcome() {
    output.println("Elevator interface - floor " + installationFloor
        + " (floors " + building.getLowestFloor() + " to "
        + building.getHighestFloor() + ").");
    output.println("Enter your destination floor, "
        + "or \"quit\" to exit.");
  }

  private String readPrompt() throws IOException {
    output.print("Destination floor> ");
    return input.readLine();
  }
}
