package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.HeadlessException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Runs the whole program through {@link Main#run} with in-memory streams
 * and checks the exit code and what was printed.
 *
 * <p>No test uses the network. With --mock the program uses the
 * simulated service; without it, the REST service talks to the
 * {@link FakeHttpTransport} of the test, which fails the test on any call
 * it was not prepared for. No test opens a window: with --gui the program
 * is given a launcher that only records what it was asked to open.
 */
class MainTest {

  private static final String USAGE =
      "Usage: elevator-ui [--floor N] [--host H] [--port P] "
      + "[--floors C] [--elevators K] [--gui] [--mock]";

  /** The central system of each test; new for every test. */
  private final FakeHttpTransport central = new FakeHttpTransport();

  /** The windows the program asked to open; new for every test. */
  private final List<Window> windows = new ArrayList<>();

  /** Records the window instead of opening it. */
  private final GuiLauncher recordingLauncher =
      (floor, building, service) ->
          windows.add(new Window(floor, building, service));

  private final ByteArrayOutputStream capturedOut =
      new ByteArrayOutputStream();

  private final ByteArrayOutputStream capturedErr =
      new ByteArrayOutputStream();

  /**
   * Runs the program on input the user "types".
   *
   * @param typed The lines the user "types".
   * @param args The command-line arguments.
   * @return The exit code.
   */
  private int run(final String typed, final String... args) {
    return run(new ByteArrayInputStream(
        typed.getBytes(StandardCharsets.UTF_8)), args);
  }

  private int run(final InputStream in, final String... args) {
    return Main.run(args, in,
        new PrintStream(capturedOut, true, StandardCharsets.UTF_8),
        new PrintStream(capturedErr, true, StandardCharsets.UTF_8),
        () -> central);
  }

  /**
   * Runs the program with the given window launcher.
   *
   * @param in Where user input is read from.
   * @param launcher Opens the window of --gui.
   * @param args The command-line arguments.
   * @return The exit code.
   */
  private int runWith(final InputStream in, final GuiLauncher launcher,
                      final String... args) {
    return Main.run(args, in,
        new PrintStream(capturedOut, true, StandardCharsets.UTF_8),
        new PrintStream(capturedErr, true, StandardCharsets.UTF_8),
        () -> central, launcher);
  }

  private int runGui(final String... args) {
    return runWith(new ByteArrayInputStream(new byte[0]),
        recordingLauncher, args);
  }

  private String out() {
    return capturedOut.toString(StandardCharsets.UTF_8);
  }

  private String err() {
    return capturedErr.toString(StandardCharsets.UTF_8);
  }

  /**
   * Builds the text that printing the given lines produces.
   *
   * @param lines The expected lines, without line endings.
   * @return The lines, each followed by the platform line separator.
   */
  private static String lines(final String... lines) {
    final StringBuilder text = new StringBuilder();
    for (final String line : lines) {
      text.append(line).append(System.lineSeparator());
    }
    return text.toString();
  }

  @Test
  void unknownArgumentPrintsErrorAndUsageAndReturnsTwo() {
    final int exitCode = run("", "--speed", "3");
    assertEquals(2, exitCode);
    assertEquals(lines("Error: Unknown argument: --speed", USAGE), err());
    assertEquals("", out());
  }

  @Test
  void argumentWithoutValuePrintsErrorAndUsageAndReturnsTwo() {
    final int exitCode = run("", "--floor");
    assertEquals(2, exitCode);
    assertEquals(
        lines("Error: Missing value after --floor.", USAGE), err());
    assertEquals("", out());
  }

  @Test
  void nonNumericValuePrintsErrorAndUsageAndReturnsTwo() {
    final int exitCode = run("", "--floor", "abc");
    assertEquals(2, exitCode);
    assertEquals(lines(
        "Error: --floor expects a whole number, got \"abc\".", USAGE),
        err());
    assertEquals("", out());
  }

  @Test
  void valueOutsideLimitsPrintsErrorAndUsageAndReturnsTwo() {
    final int exitCode = run("", "--elevators", "21");
    assertEquals(2, exitCode);
    assertEquals(lines(
        "Error: --elevators must be between 2 and 20, got 21.", USAGE),
        err());
    assertEquals("", out());
  }

  @Test
  void installationFloorAboveBuildingPrintsErrorAndReturnsTwo() {
    final int exitCode = run("", "--floor", "3");
    assertEquals(2, exitCode);
    assertEquals(lines(
        "Error: installation floor 3 is outside the building (0 to 2)."),
        err());
    assertEquals("", out());
  }

  @Test
  void installationFloorBelowGroundPrintsErrorAndReturnsTwo() {
    final int exitCode = run("", "--floor", "-1");
    assertEquals(2, exitCode);
    assertEquals(lines(
        "Error: installation floor -1 is outside the building (0 to 2)."),
        err());
    assertEquals("", out());
  }

  @Test
  void normalRunShowsDialogueAndReturnsZero() {
    final int exitCode = run("2\nquit\n", "--mock");
    assertEquals(0, exitCode);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        "Destination floor>   Take elevator A.",
        "Destination floor> Goodbye."),
        out());
    assertEquals("", err());
  }

  @Test
  void floorArgumentsSetInstallationFloorAndBuildingHeight() {
    final int exitCode = run("quit\n", "--floors", "5", "--floor", "4");
    assertEquals(0, exitCode);
    assertTrue(out().startsWith(
        "Elevator interface - floor 4 (floors 0 to 4)."), out());
  }

  @Test
  void topFloorOfBuildingIsAcceptedAsInstallationFloor() {
    final int exitCode = run("0\nquit\n", "--floor", "2", "--mock");
    assertEquals(0, exitCode);
    assertTrue(out().contains("Take elevator A."), out());
    assertEquals("", err());
  }

  @Test
  void elevatorsArgumentSetsHowManyElevatorsAreAssigned() {
    final int exitCode =
        run("1\n2\n1\n2\nquit\n", "--elevators", "3", "--mock");
    assertEquals(0, exitCode);
    final String out = out();
    final int first = out.indexOf("Take elevator A.");
    final int second = out.indexOf("Take elevator B.", first + 1);
    final int third = out.indexOf("Take elevator C.", second + 1);
    final int fourth = out.indexOf("Take elevator A.", third + 1);
    assertTrue(first >= 0 && second > first && third > second
        && fourth > third, out);
  }

  @Test
  void hostAndPortArgumentsAreAcceptedWithoutChangingTheDialogue() {
    final int exitCode = run("2\nquit\n",
        "--host", "central.example", "--port", "9090", "--mock");
    assertEquals(0, exitCode);
    assertTrue(out().contains("Take elevator A."), out());
    assertEquals("", err());
  }

  @Test
  void withoutMockRequestsGoToTheCentralSystemAtHostAndPort() {
    central.answer(200, "{\"requestId\": \"R-000001\", "
        + "\"status\": \"ASSIGNED\", \"elevator\": \"B\"}");
    final int exitCode = run("2\nquit\n",
        "--host", "central.example", "--port", "9090");
    assertEquals(0, exitCode);
    assertTrue(out().contains("Take elevator B."), out());
    assertEquals(List.of("POST http://central.example:9090/requests "
        + "{\"startFloor\":0,\"destinationFloor\":2}"), central.calls());
    assertEquals("", err());
  }

  @Test
  void withoutMockAndCentralSystemDownUserIsToldAndRunReturnsZero() {
    central.fail(new ConnectException("Connection refused"));
    final int exitCode = run("2\nquit\n");
    assertEquals(0, exitCode);
    assertEquals(lines(
        "Elevator interface - floor 0 (floors 0 to 2).",
        "Enter your destination floor, or \"quit\" to exit.",
        "Destination floor>   The elevator system is not responding. "
            + "Please try again.",
        "Destination floor> Goodbye."),
        out());
    assertEquals("", err());
  }

  @Test
  void withoutMockInvalidHostPrintsErrorAndUsageAndReturnsTwo() {
    final int exitCode = run("", "--host", "a/b");
    assertEquals(2, exitCode);
    assertEquals(lines("Error: Not a valid host: \"a/b\".", USAGE), err());
    assertEquals("", out());
  }

  @Test
  void withMockHostIsNotUsedSoAnInvalidOneIsNotRejected() {
    final int exitCode = run("2\nquit\n", "--host", "a/b", "--mock");
    assertEquals(0, exitCode);
    assertTrue(out().contains("Take elevator A."), out());
    assertEquals("", err());
  }

  @Test
  void badUserInputDoesNotChangeTheExitCode() {
    final int exitCode = run("abc\n9\nquit\n");
    assertEquals(0, exitCode);
    assertTrue(out().contains("\"abc\" is not a floor number."), out());
    assertTrue(out().contains("Floor 9 is out of range (0 to 2)."), out());
    assertEquals("", err());
  }

  @Test
  void endOfInputWithoutQuitReturnsZero() {
    final int exitCode = run("");
    assertEquals(0, exitCode);
    assertTrue(out().endsWith(lines("Destination floor> Goodbye.")), out());
    assertEquals("", err());
  }

  @Test
  void inputThatCannotBeReadPrintsErrorAndReturnsOne() {
    final InputStream broken = new InputStream() {
      @Override
      public int read() throws IOException {
        throw new IOException("keyboard unplugged");
      }
    };
    final int exitCode = run(broken);
    assertEquals(1, exitCode);
    assertEquals(
        lines("Error reading input: keyboard unplugged"), err());
    assertFalse(out().contains("Goodbye."), out());
  }

  @Test
  void guiOpensWindowAtInstallationFloorAndReturnsZero() {
    final int exitCode =
        runGui("--gui", "--mock", "--floors", "5", "--floor", "3");
    assertEquals(0, exitCode);
    assertEquals(1, windows.size());
    assertEquals(3, windows.get(0).floor());
    assertEquals(0, windows.get(0).building().getLowestFloor());
    assertEquals(4, windows.get(0).building().getHighestFloor());
    assertEquals("", out());
    assertEquals("", err());
  }

  @Test
  void guiWithMockGivesTheWindowTheSimulatedService() {
    runGui("--gui", "--mock");
    assertTrue(windows.get(0).service() instanceof MockAssignmentService);
  }

  @Test
  void guiWithoutMockGivesTheWindowTheCentralSystemWithoutCallingIt() {
    runGui("--gui", "--host", "central.example", "--port", "9090");
    assertTrue(windows.get(0).service() instanceof RestAssignmentService);
    assertEquals(List.of(), central.calls());
  }

  @Test
  void guiDoesNotReadTheInput() {
    final InputStream broken = new InputStream() {
      @Override
      public int read() throws IOException {
        throw new IOException("keyboard unplugged");
      }
    };
    final int exitCode = runWith(broken, recordingLauncher, "--gui");
    assertEquals(0, exitCode);
    assertEquals(1, windows.size());
    assertEquals("", err());
  }

  @Test
  void guiWithoutScreenPrintsErrorAndReturnsOne() {
    final GuiLauncher noScreen = (floor, building, service) -> {
      throw new HeadlessException();
    };
    final int exitCode = runWith(
        new ByteArrayInputStream(new byte[0]), noScreen, "--gui", "--mock");
    assertEquals(1, exitCode);
    assertEquals(
        lines("Error: --gui needs a screen, and none is available."), err());
    assertEquals("", out());
  }

  @Test
  void guiWithBadArgumentReturnsTwoWithoutOpeningWindow() {
    final int exitCode = runGui("--gui", "--floor", "9");
    assertEquals(2, exitCode);
    assertEquals(List.of(), windows);
  }

  @Test
  void guiWithInvalidHostPrintsUsageAndReturnsTwoWithoutOpeningWindow() {
    final int exitCode = runGui("--gui", "--host", "a/b");
    assertEquals(2, exitCode);
    assertEquals(lines("Error: Not a valid host: \"a/b\".", USAGE), err());
    assertEquals(List.of(), windows);
  }

  @Test
  void withoutGuiNoWindowIsOpenedAndTheConsoleRuns() {
    final int exitCode = runWith(new ByteArrayInputStream(
        "2\nquit\n".getBytes(StandardCharsets.UTF_8)),
        recordingLauncher, "--mock");
    assertEquals(0, exitCode);
    assertEquals(List.of(), windows);
    assertTrue(out().contains("Take elevator A."), out());
  }

  /** What the program asked the launcher to open. */
  private record Window(int floor, BuildingConfiguration building,
                        AssignmentService service) {
  }
}
