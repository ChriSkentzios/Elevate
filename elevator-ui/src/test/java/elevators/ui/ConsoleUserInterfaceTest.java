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

  private final BuildingConfiguration building =
      new BuildingConfiguration(0, 3);

  /**
   * @param floor The installation floor.
   * @param typed The lines the user "types".
   * @return Everything the interface printed.
   */
  private String run(final int floor, final String typed)
          throws IOException {
    final BufferedReader in = new BufferedReader(new InputStreamReader(
        new ByteArrayInputStream(typed.getBytes(StandardCharsets.UTF_8)),
        StandardCharsets.UTF_8));
    final ByteArrayOutputStream captured = new ByteArrayOutputStream();
    final PrintStream out =
        new PrintStream(captured, true, StandardCharsets.UTF_8);
    final AssignmentService service = new MockAssignmentService(2);
    new ConsoleUserInterface(floor, building, service, in, out).run();
    return captured.toString(StandardCharsets.UTF_8);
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
