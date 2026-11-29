package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Drives the screen logic of the window without a screen: the calls to
 * the service are kept by a {@link ManualBackgroundCaller} until the test
 * runs them, and time passes only when the test moves the clock of a
 * {@link ManualScheduler}.
 */
class DestinationScreenTest {

  private static final String WAIT =
      "No elevator is free right now. Please wait...";

  private static final String NOT_RESPONDING =
      "The elevator system is not responding. Please try again.";

  private static final String PROMPT = "Enter your destination floor.";

  private static final Duration TWO_SECONDS = Duration.ofSeconds(2);

  private static final Duration TEN_SECONDS = Duration.ofSeconds(10);

  private static final Duration ONE_MILLISECOND = Duration.ofMillis(1);

  /** Floors 0 to 2. */
  private final BuildingConfiguration building =
      new BuildingConfiguration(0, 3);

  /** Floors 0 to 199, the tallest building allowed. */
  private final BuildingConfiguration tallBuilding =
      new BuildingConfiguration(0, 200);

  private final ManualBackgroundCaller caller = new ManualBackgroundCaller();

  private final ManualScheduler scheduler = new ManualScheduler();

  /** What the screen showed after each change, one line per change. */
  private final List<String> shown = new ArrayList<>();

  /** The screen of the test, read by the change listener. */
  private DestinationScreen current;

  /**
   * Creates the screen of the test.
   *
   * @param floor The installation floor.
   * @param buildingConfig The floor bounds.
   * @param service The service that assigns elevators.
   * @return The screen, also kept for the change listener.
   */
  private DestinationScreen screen(final int floor,
                                   final BuildingConfiguration buildingConfig,
                                   final AssignmentService service) {
    current = new DestinationScreen(floor, buildingConfig, service, caller,
        scheduler, () -> shown.add(current.title() + "|" + current.entry()
            + "|" + current.message() + "|" + current.elevator()));
    return current;
  }

  /** A screen at floor 0 of floors 0 to 2, assigning at once. */
  private DestinationScreen screen() {
    return screen(0, building, new MockAssignmentService(2));
  }

  /** A screen at floor 0 of floors 0 to 2, with the given service. */
  private DestinationScreen screen(final AssignmentService service) {
    return screen(0, building, service);
  }

  /** Presses the digit keys of the given text, one by one. */
  private static void type(final DestinationScreen target,
                           final String digits) {
    for (final char digit : digits.toCharArray()) {
      target.pressDigit(digit - '0');
    }
  }

  /** Types a destination, presses Go and lets the call run. */
  private void request(final DestinationScreen target,
                       final String digits) {
    type(target, digits);
    target.pressCall();
    caller.runNext();
  }

  /** Lets the given number of status checks happen, 2 s apart. */
  private void checkStatus(final int times) {
    for (int i = 0; i < times; i++) {
      scheduler.advance(TWO_SECONDS);
      caller.runNext();
    }
  }

  private static RestAssignmentService central(
      final FakeHttpTransport transport) {
    return new RestAssignmentService("localhost", 8080, transport);
  }

  @Test
  void titleShowsInstallationFloorAndFloorRange() {
    final DestinationScreen screen =
        screen(1, building, new MockAssignmentService(2));
    assertEquals("Elevator interface - floor 1 (floors 0 to 2).",
        screen.title());
  }

  @Test
  void newScreenShowsPromptWithKeypadOnAndNoElevator() {
    final DestinationScreen screen = screen();
    assertEquals(PROMPT, screen.message());
    assertEquals("", screen.entry());
    assertEquals("", screen.elevator());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void digitsPressedAppearInTheEntry() {
    final DestinationScreen screen =
        screen(0, tallBuilding, new MockAssignmentService(2));
    type(screen, "125");
    assertEquals("125", screen.entry());
  }

  @Test
  void entryOfBuildingWithFloorsZeroToTwoTakesOneDigit() {
    final DestinationScreen screen = screen();
    type(screen, "12");
    assertEquals("1", screen.entry());
  }

  @Test
  void entryOfBuildingWithTwoHundredFloorsTakesThreeDigits() {
    final DestinationScreen screen =
        screen(0, tallBuilding, new MockAssignmentService(2));
    type(screen, "1257");
    assertEquals("125", screen.entry());
  }

  @Test
  void leadingZeroIsReplacedByTheNextDigit() {
    final DestinationScreen screen =
        screen(0, tallBuilding, new MockAssignmentService(2));
    type(screen, "05");
    assertEquals("5", screen.entry());
  }

  @Test
  void deleteRemovesTheLastDigit() {
    final DestinationScreen screen =
        screen(0, tallBuilding, new MockAssignmentService(2));
    type(screen, "12");
    screen.pressDelete();
    assertEquals("1", screen.entry());
  }

  @Test
  void deleteWithEmptyEntryLeavesItEmpty() {
    final DestinationScreen screen = screen();
    screen.pressDelete();
    assertEquals("", screen.entry());
    assertEquals(PROMPT, screen.message());
  }

  @Test
  void numberThatIsNotOneDigitIsRejected() {
    final DestinationScreen screen = screen();
    assertThrows(IllegalArgumentException.class,
        () -> screen.pressDigit(10));
    assertThrows(IllegalArgumentException.class,
        () -> screen.pressDigit(-1));
  }

  @Test
  void goWithoutDestinationDoesNothing() {
    final DestinationScreen screen = screen();
    screen.pressCall();
    assertEquals(0, caller.pendingCount());
    assertEquals(PROMPT, screen.message());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void assignedElevatorIsShownWithItsMessage() {
    final DestinationScreen screen = screen();
    request(screen, "2");
    assertEquals("A", screen.elevator());
    assertEquals("Take elevator A.", screen.message());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void consecutiveRequestsGetElevatorsInRotation() {
    final DestinationScreen screen = screen();
    request(screen, "2");
    request(screen, "1");
    assertEquals("B", screen.elevator());
    assertEquals("Take elevator B.", screen.message());
  }

  @Test
  void serviceIsCalledOnlyWhenTheBackgroundCallRuns() {
    final CountingService service =
        new CountingService(new MockAssignmentService(2));
    final DestinationScreen screen = screen(service);
    type(screen, "2");
    screen.pressCall();
    assertEquals(0, service.calls);
    assertEquals(1, caller.pendingCount());
    caller.runNext();
    assertEquals(1, service.calls);
  }

  @Test
  void keypadIsOffAndMessageEmptyWhileRequestIsInProgress() {
    final DestinationScreen screen = screen();
    type(screen, "2");
    screen.pressCall();
    assertFalse(screen.isInputEnabled());
    assertEquals("", screen.message());
    assertEquals("2", screen.entry());
  }

  @Test
  void keysPressedWhileRequestIsInProgressAreIgnored() {
    final DestinationScreen screen = screen();
    type(screen, "2");
    screen.pressCall();
    screen.pressDigit(1);
    screen.pressDelete();
    screen.pressCall();
    assertEquals("2", screen.entry());
    assertEquals(1, caller.pendingCount());
  }

  @Test
  void floorOutOfRangeIsRefusedWithoutCallingTheService() {
    final DestinationScreen screen = screen();
    type(screen, "9");
    screen.pressCall();
    assertEquals("Floor 9 is out of range (0 to 2).", screen.message());
    assertEquals(0, caller.pendingCount());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void floorOutOfRangeOfTallBuildingIsRefused() {
    final DestinationScreen screen =
        screen(0, tallBuilding, new MockAssignmentService(2));
    type(screen, "250");
    screen.pressCall();
    assertEquals("Floor 250 is out of range (0 to 199).", screen.message());
  }

  @Test
  void sameFloorIsRefusedWithAlreadyThereMessage() {
    final DestinationScreen screen =
        screen(1, building, new MockAssignmentService(2));
    type(screen, "1");
    screen.pressCall();
    assertEquals("You are already on floor 1.", screen.message());
    assertEquals(0, caller.pendingCount());
  }

  @Test
  void waitingRequestShowsWaitMessageWithKeypadOff() {
    final DestinationScreen screen = screen(new MockAssignmentService(2, 3));
    request(screen, "2");
    assertEquals(WAIT, screen.message());
    assertEquals("", screen.elevator());
    assertFalse(screen.isInputEnabled());
  }

  @Test
  void waitingRequestIsCheckedTwoSecondsAfterTheAnswer() {
    final DestinationScreen screen = screen(new MockAssignmentService(2, 3));
    request(screen, "2");
    assertEquals(List.of(TWO_SECONDS), scheduler.delays());
    scheduler.advance(TWO_SECONDS.minus(ONE_MILLISECOND));
    assertEquals(0, caller.pendingCount());
    scheduler.advance(ONE_MILLISECOND);
    assertEquals(1, caller.pendingCount());
  }

  @Test
  void waitingRequestIsCheckedEveryTwoSecondsUntilAssigned() {
    final DestinationScreen screen = screen(new MockAssignmentService(2, 3));
    request(screen, "2");
    checkStatus(3);
    assertEquals("A", screen.elevator());
    assertEquals("Take elevator A.", screen.message());
    // Three checks 2 s apart, then the clearing of the screen.
    final List<Duration> expected =
        new ArrayList<>(Collections.nCopies(3, TWO_SECONDS));
    expected.add(TEN_SECONDS);
    assertEquals(expected, scheduler.delays());
  }

  @Test
  void keypadStaysOffWhileTheRequestWaits() {
    final DestinationScreen screen = screen(new MockAssignmentService(2, 3));
    request(screen, "2");
    checkStatus(2);
    assertFalse(screen.isInputEnabled());
    assertEquals(WAIT, screen.message());
  }

  @Test
  void longWaitGoesOnUntilAnElevatorIsAssigned() {
    // 1000 checks of 2 seconds: over half an hour of waiting.
    final DestinationScreen screen =
        screen(new MockAssignmentService(2, 1000));
    request(screen, "2");
    checkStatus(999);
    assertEquals(WAIT, screen.message());
    checkStatus(1);
    assertEquals("Take elevator A.", screen.message());
  }

  @Test
  void requestCodeIsNeverShownToTheUser() {
    final DestinationScreen screen = screen(new MockAssignmentService(2, 3));
    request(screen, "2");
    checkStatus(3);
    scheduler.advance(TEN_SECONDS);
    assertFalse(shown.isEmpty());
    for (final String line : shown) {
      assertFalse(line.contains("R-"), line);
    }
  }

  @Test
  void serviceFailureOnRequestShowsNotRespondingAndKeepsTheDestination() {
    final DestinationScreen screen =
        screen(new MockAssignmentService(2).failOnRequest(1));
    request(screen, "2");
    assertEquals(NOT_RESPONDING, screen.message());
    assertEquals("2", screen.entry());
    assertEquals("", screen.elevator());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void goAfterNotRespondingTriesTheSameDestinationAgain() {
    final DestinationScreen screen =
        screen(new MockAssignmentService(2).failOnRequest(1));
    request(screen, "2");
    screen.pressCall();
    caller.runNext();
    assertEquals("Take elevator A.", screen.message());
  }

  @Test
  void serviceFailureWhileWaitingShowsNotRespondingWithKeypadOn() {
    final DestinationScreen screen =
        screen(new MockAssignmentService(2, 3).failOnStatusCheck(2));
    request(screen, "2");
    checkStatus(2);
    assertEquals(NOT_RESPONDING, screen.message());
    assertTrue(screen.isInputEnabled());
    assertEquals(0, caller.pendingCount());
  }

  @Test
  void refusalOfTheCentralSystemShowsItsReason() {
    final FakeHttpTransport transport = new FakeHttpTransport()
        .answer(400, "{\"error\": \"Floor 2 is closed.\"}");
    final DestinationScreen screen = screen(central(transport));
    request(screen, "2");
    assertEquals("Floor 2 is closed.", screen.message());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void refusalWithoutReasonShowsGeneralRefusal() {
    final FakeHttpTransport transport =
        new FakeHttpTransport().answer(400, "Bad Request");
    final DestinationScreen screen = screen(central(transport));
    request(screen, "2");
    assertEquals("The elevator system refused this request.",
        screen.message());
  }

  @Test
  void unknownRequestWhileWaitingIsShown() {
    final FakeHttpTransport transport = new FakeHttpTransport()
        .answer(200, "{\"requestId\": \"R-000001\", "
            + "\"status\": \"WAITING\", \"elevator\": null}")
        .answer(404, "");
    final DestinationScreen screen = screen(central(transport));
    request(screen, "2");
    checkStatus(1);
    assertEquals("The elevator system does not know this request.",
        screen.message());
    assertTrue(screen.isInputEnabled());
  }

  @Test
  void screenClearsTenSecondsAfterAnElevatorIsShown() {
    final DestinationScreen screen = screen();
    request(screen, "2");
    scheduler.advance(TEN_SECONDS.minus(ONE_MILLISECOND));
    assertEquals("A", screen.elevator());
    scheduler.advance(ONE_MILLISECOND);
    assertEquals("", screen.elevator());
    assertEquals("", screen.entry());
    assertEquals(PROMPT, screen.message());
  }

  @Test
  void screenClearsTenSecondsAfterRefusal() {
    final DestinationScreen screen = screen();
    type(screen, "9");
    screen.pressCall();
    scheduler.advance(TEN_SECONDS);
    assertEquals("", screen.entry());
    assertEquals(PROMPT, screen.message());
  }

  @Test
  void digitAfterResultStartsNewDestinationAndStopsTheClearing() {
    final DestinationScreen screen = screen();
    request(screen, "2");
    screen.pressDigit(1);
    assertEquals("1", screen.entry());
    assertEquals("", screen.elevator());
    assertEquals(PROMPT, screen.message());
    assertEquals(0, scheduler.pendingCount());
  }

  @Test
  void deleteAfterResultClearsTheScreen() {
    final DestinationScreen screen = screen();
    request(screen, "2");
    screen.pressDelete();
    assertEquals("", screen.entry());
    assertEquals("", screen.elevator());
    assertEquals(PROMPT, screen.message());
    assertEquals(0, scheduler.pendingCount());
  }

  @Test
  void listenerIsToldOfEveryChange() {
    final DestinationScreen screen = screen();
    type(screen, "2");
    screen.pressCall();
    caller.runNext();
    scheduler.advance(TEN_SECONDS);
    // Digit, request sent, elevator shown, screen cleared.
    assertEquals(4, shown.size(), shown.toString());
  }

  /** Passes every call to another service and counts them. */
  private static final class CountingService implements AssignmentService {

    private final AssignmentService target;

    private int calls;

    CountingService(final AssignmentService service) {
      this.target = service;
    }

    @Override
    public AssignmentResult requestElevator(final AssignmentRequest request)
        throws ElevatorRequestException {
      calls++;
      return target.requestElevator(request);
    }

    @Override
    public AssignmentResult checkStatus(final String requestId)
        throws ElevatorRequestException {
      calls++;
      return target.checkStatus(requestId);
    }
  }
}
