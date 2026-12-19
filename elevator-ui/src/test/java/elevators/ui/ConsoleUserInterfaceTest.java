package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import org.junit.jupiter.api.Test;

/**
 * Drives the whole dialogue with in-memory streams, so no console or
 * typing is needed.
 */
class ConsoleUserInterfaceTest {

  private static final String PROMPT = "Destination floor> ";

  /** The last thing the dialogue prints, however it ends. */
  private static final String GOODBYE =
      PROMPT + "Goodbye." + System.lineSeparator();

  private static final String WAIT =
      "  No elevator is free right now. Please wait...";

  private static final String NOT_RESPONDING =
      "  The elevator system is not responding. Please try again.";

  /** The pause the interface must make before each status check. */
  private static final Duration TWO_SECONDS = Duration.ofSeconds(2);

  private final BuildingConfiguration building =
      new BuildingConfiguration(0, 3);

  /** Records the pauses instead of waiting; new for every test. */
  private final RecordingSleeper sleeper = new RecordingSleeper();

  /**
   * Runs the dialogue with a service that assigns every request at once.
   *
   * @param floor The installation floor.
   * @param typed The lines the user "types".
   * @return Everything the interface printed.
   */
  private String run(final int floor, final String typed)
          throws IOException {
    return run(floor, typed, new MockAssignmentService(2), sleeper);
  }

  /**
   * Runs the dialogue with the given service and sleeper.
   *
   * @param floor The installation floor.
   * @param typed The lines the user "types".
   * @param service The service that assigns elevators.
   * @param pauser What the interface waits with.
   * @return Everything the interface printed.
   */
  private String run(final int floor, final String typed,
                     final AssignmentService service, final Sleeper pauser)
          throws IOException {
    final BufferedReader in = new BufferedReader(new InputStreamReader(
        new ByteArrayInputStream(typed.getBytes(StandardCharsets.UTF_8)),
        StandardCharsets.UTF_8));
    final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    final PrintStream out =
        new PrintStream(captured, true, StandardCharsets.UTF_8);
    new ConsoleUserInterface(floor, building, service, in, out, pauser)
        .run();
    return captured.toString(StandardCharsets.UTF_8);
  }

  /**
   * Runs the dialogue at floor 0 with a service that keeps every request
   * waiting until the given status check.
   *
   * @param typed The lines the user "types".
   * @param checksUntilAssigned On which status check a request is
   *     assigned.
   * @return Everything the interface printed.
   */
  private String runWaiting(final String typed,
                            final int checksUntilAssigned)
          throws IOException {
    return run(0, typed,
        new MockAssignmentService(2, checksUntilAssigned), sleeper);
  }

  private static String lines(final String... lines) {
    final StringBuilder text = new StringBuilder();
    for (final String line : lines) {
      text.append(line).append(System.lineSeparator());
    }
    return text.toString();
  }

  @Test
  void requestAssignedAtOnceIsShownWithoutWaiting() throws IOException {
    final String out = run(0, "2\n1\nquit\n");
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + "  Take elevator A.",
        PROMPT + "  Take elevator B.",
        PROMPT + "Goodbye."), out);
    assertEquals(Collections.emptyList(), sleeper.pauses());
  }

  @Test
  void waitingRequestShowsWaitMessageThenElevator() throws IOException {
    final String out = runWaiting("2\nquit\n", 3);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + WAIT,
        "  Take elevator A.",
        PROMPT + "Goodbye."), out);
  }

  @Test
  void waitingRequestPausesTwoSecondsBeforeEachStatusCheck()
      throws IOException {
    runWaiting("2\nquit\n", 3);
    assertEquals(Collections.nCopies(3, TWO_SECONDS), sleeper.pauses());
  }

  @Test
  void waitingUserIsServedBeforeTheNextLineIsRead() throws IOException {
    final String out = runWaiting("2\n1\nquit\n", 2);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + WAIT,
        "  Take elevator A.",
        PROMPT + WAIT,
        "  Take elevator B.",
        PROMPT + "Goodbye."), out);
    assertEquals(4, sleeper.pauses().size());
  }

  @Test
  void requestCodeIsNeverShownToTheUser() throws IOException {
    final String out = runWaiting("2\nquit\n", 3);
    assertFalse(out.contains("R-"), out);
  }

  @Test
  void longWaitGoesOnUntilAnElevatorIsAssigned() throws IOException {
    // 1000 checks of 2 seconds: over half an hour of waiting.
    final String out = runWaiting("2\nquit\n", 1000);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + WAIT,
        "  Take elevator A.",
        PROMPT + "Goodbye."), out);
    assertEquals(1000, sleeper.pauses().size());
  }

  @Test
  void serviceFailureOnRequestShowsNotRespondingAndDialogueGoesOn()
      throws IOException {
    final String out = run(0, "2\n1\nquit\n",
        new MockAssignmentService(2).failOnRequest(1), sleeper);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + NOT_RESPONDING,
        PROMPT + "  Take elevator A.",
        PROMPT + "Goodbye."), out);
  }

  @Test
  void unansweredStatusCheckIsTriedAgainAndWaitGoesOn() throws IOException {
    final String out = run(0, "2\nquit\n",
        new MockAssignmentService(2, 3).failOnStatusCheck(2), sleeper);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + WAIT,
        "  Take elevator A.",
        PROMPT + "Goodbye."), out);
    // Three answered checks and the one that failed.
    assertEquals(4, sleeper.pauses().size());
  }

  @Test
  void serviceFailureWhileWaitingShowsNotRespondingAndDialogueGoesOn()
      throws IOException {
    final String out = run(0, "2\n1\nquit\n",
        new MockAssignmentService(2, 3).failOnStatusChecks(2, 3), sleeper);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        PROMPT + WAIT,
        NOT_RESPONDING,
        PROMPT + WAIT,
        "  Take elevator A.",
        PROMPT + "Goodbye."), out);
    // One answered and three failed checks, three for the next user.
    assertEquals(7, sleeper.pauses().size());
  }

  @Test
  void fullCentralSystemAsksUserToTryAgainLater() throws IOException {
    final FakeHttpTransport transport = new FakeHttpTransport()
        .answer(503, "{\"error\": \"The waiting queue is full.\"}");
    final String out = run(0, "2\nquit\n",
        new RestAssignmentService("localhost", 8080, transport), sleeper);
    assertTrue(out.contains(PROMPT + "  The elevator system is busy right"
        + " now. Please try again in a moment."), out);
  }

  @Test
  void interruptedWaitEndsDialogueAndKeepsThreadInterrupted()
      throws IOException {
    final Sleeper interrupted = duration -> {
      throw new InterruptedException();
    };
    try {
      final String out = run(0, "2\n1\nquit\n",
          new MockAssignmentService(2, 3), interrupted);
      assertTrue(Thread.currentThread().isInterrupted());
      assertEquals(lines(
          "Elevator interface - floor 0 (floors 0 to 2).",
          "Enter your destination floor, or \"quit\" to exit.",
          PROMPT + WAIT,
          "Goodbye."), out);
    } finally {
      // Clear the flag so that later tests start on a clean thread.
      Thread.interrupted();
    }
  }

  @Test
  void validDestinationShowsAssignedElevator() throws IOException {
    final String out = run(0, "2\nquit\n");
    assertTrue(out.contains("Take elevator A."), out);
  }

  @Test
  void nonNumericInputShowsHintAndContinues() throws IOException {
    final String out = run(0, "abc\n2\nquit\n");
    assertTrue(out.contains("is not a floor number"), out);
    assertTrue(out.contains("Take elevator"), out);
  }

  @Test
  void outOfRangeFloorShowsRangeMessage() throws IOException {
    final String out = run(0, "9\nquit\n");
    assertTrue(out.contains("out of range"), out);
  }

  @Test
  void sameFloorShowsAlreadyThereMessage() throws IOException {
    final String out = run(1, "1\nquit\n");
    assertTrue(out.contains("already on floor 1"), out);
  }

  @Test
  void quitEndsDialogueAndIgnoresLaterLines() throws IOException {
    final String out = run(0, "quit\n2\n");
    assertFalse(out.contains("Take elevator"), out);
    assertTrue(out.endsWith(GOODBYE), out);
  }

  @Test
  void exitEndsDialogueLikeQuit() throws IOException {
    final String out = run(0, "exit\n2\n");
    assertFalse(out.contains("Take elevator"), out);
    assertTrue(out.endsWith(GOODBYE), out);
  }

  @Test
  void upperCaseQuitEndsDialogue() throws IOException {
    final String out = run(0, "QUIT\n2\n");
    assertFalse(out.contains("Take elevator"), out);
    assertTrue(out.endsWith(GOODBYE), out);
  }

  @Test
  void mixedCaseExitEndsDialogue() throws IOException {
    final String out = run(0, "Exit\n2\n");
    assertFalse(out.contains("Take elevator"), out);
    assertTrue(out.endsWith(GOODBYE), out);
  }

  @Test
  void endOfInputWithoutQuitServesRequestsThenSaysGoodbye()
      throws IOException {
    final String out = run(0, "2\n");
    assertTrue(out.contains("Take elevator A."), out);
    assertTrue(out.endsWith(GOODBYE), out);
  }

  @Test
  void emptyInputSaysGoodbye() throws IOException {
    final String out = run(0, "");
    assertTrue(out.endsWith(GOODBYE), out);
  }

  @Test
  void blankLinesAreSkippedWithoutAnErrorMessage() throws IOException {
    final String out = run(0, "\n   \n\t\n2\nquit\n");
    assertFalse(out.contains("is not a floor number"), out);
    assertTrue(out.contains("Take elevator A."), out);
    assertEquals(5, countOccurrences(out, PROMPT), out);
  }

  @Test
  void spacesAroundFloorNumberAreIgnored() throws IOException {
    final String out = run(0, "  2  \nquit\n");
    assertTrue(out.contains("Take elevator A."), out);
  }

  @Test
  void wordStartingWithQuitIsTreatedAsBadFloorNumber() throws IOException {
    final String out = run(0, "quitting\nquit\n");
    assertTrue(out.contains("\"quitting\" is not a floor number."), out);
  }

  @Test
  void welcomeShowsInstallationFloorAndFloorRange() throws IOException {
    final String out = run(1, "quit\n");
    assertTrue(out.startsWith(
        "Elevator interface - floor 1 (floors 0 to 2)."), out);
    assertTrue(out.contains(
        "Enter your destination floor, or \"quit\" to exit."), out);
  }

  @Test
  void consecutiveRequestsGetElevatorsInRotation() throws IOException {
    final String out = run(0, "2\n1\nquit\n");
    final int first = out.indexOf("Take elevator A.");
    final int second = out.indexOf("Take elevator B.");
    assertTrue(first >= 0 && second > first, out);
  }

  private static int countOccurrences(final String text,
                                      final String part) {
    int count = 0;
    int from = text.indexOf(part);
    while (from >= 0) {
      count++;
      from = text.indexOf(part, from + part.length());
    }
    return count;
  }
}
