package elevators.ui;

import java.time.Duration;

/**
 * What the graphical interface at one installation floor shows and does,
 * without any Swing: the user types a destination on a keypad, presses
 * Go, and is shown the letter of the elevator to take.
 *
 * <p>It behaves as {@link ConsoleUserInterface} does and shows the same
 * messages. If no elevator is free, the user is asked to wait and the
 * status of the request is checked {@link #STATUS_CHECK_INTERVAL} after
 * each answer, for as long as it takes; the keypad stays off meanwhile,
 * because the same user is still at the screen. If the service does not
 * answer, the user is told so, the destination stays on the screen and
 * pressing Go again tries again. The request code is never shown.
 *
 * <p>{@link #RESULT_DISPLAY_TIME} after a result the screen clears for the
 * next user. A key pressed before then clears it at once, so the next user
 * never has to wait for it.
 *
 * <p>The service is never called from here: every call goes through the
 * {@link BackgroundCaller}, and every pause through the {@link Scheduler}.
 * The unit tests give both as fakes, so the whole behaviour is tested
 * without a screen, threads or real waiting.
 *
 * <p>Not thread-safe. Every method, and every listener given to the caller
 * and the scheduler, must run on one thread: in the window, the Swing
 * event dispatch thread. At most one call is in progress at a time,
 * because the keypad is off until its outcome arrives.
 */
public final class DestinationScreen {

  /** How long to wait after an answer before checking a waiting request. */
  static final Duration STATUS_CHECK_INTERVAL =
      ConsoleUserInterface.STATUS_CHECK_INTERVAL;

  /** How long a result stays on the screen if no key is pressed. */
  static final Duration RESULT_DISPLAY_TIME = Duration.ofSeconds(10);

  /** Shown while the screen waits for a destination. */
  static final String PROMPT = "Enter your destination floor.";

  /** The same text as the console shows, without its indent. */
  static final String WAIT_MESSAGE =
      "No elevator is free right now. Please wait...";

  /** The same text as the console shows, without its indent. */
  static final String NOT_RESPONDING_MESSAGE =
      "The elevator system is not responding. Please try again.";

  private static final int LARGEST_DIGIT = 9;

  /** Where the screen stands; it decides what a key press does. */
  private enum Phase {

    /** The user is typing; no result is shown. */
    TYPING,

    /** A call is in progress or a waiting request is being checked. */
    BUSY,

    /** A result or a message is shown until the screen clears. */
    SHOWING
  }

  private final int installationFloor;

  private final BuildingConfiguration building;

  private final AssignmentService assignmentService;

  private final BackgroundCaller caller;

  private final Scheduler scheduler;

  /** Told after every change of what the screen shows. */
  private final Runnable listener;

  /** How many digits the highest floor has; longer entries are cut. */
  private final int maxDigits;

  private Phase phase = Phase.TYPING;

  /** The digits typed so far; empty if none. */
  private String entry = "";

  private String message = PROMPT;

  /** The letter of the assigned elevator; empty if none is shown. */
  private String elevator = "";

  /** Clears a shown result; null if no clearing is scheduled. */
  private Scheduler.Cancellable pendingClear;

  /**
   * Creates the screen of one installation floor.
   *
   * @param floor The installation floor of this screen.
   * @param buildingConfig The building's floor bounds. Floors below 0
   *     cannot be typed on the keypad.
   * @param service The service that assigns elevators.
   * @param backgroundCaller Runs the calls to the service.
   * @param timer Runs the status checks and the clearing later.
   * @param changeListener Told after every change of what is shown.
   */
  public DestinationScreen(final int floor,
                           final BuildingConfiguration buildingConfig,
                           final AssignmentService service,
                           final BackgroundCaller backgroundCaller,
                           final Scheduler timer,
                           final Runnable changeListener) {
    this.installationFloor = floor;
    this.building = buildingConfig;
    this.assignmentService = service;
    this.caller = backgroundCaller;
    this.scheduler = timer;
    this.listener = changeListener;
    this.maxDigits = String.valueOf(buildingConfig.getHighestFloor()).length();
  }

  /**
   * Returns the line at the top of the screen, the same as the first line
   * the console prints.
   *
   * @return E.g. "Elevator interface - floor 0 (floors 0 to 2).".
   */
  public String title() {
    return "Elevator interface - floor " + installationFloor
        + " (floors " + building.getLowestFloor() + " to "
        + building.getHighestFloor() + ").";
  }

  /**
   * Returns the destination typed so far.
   *
   * @return The digits, or an empty text if none are typed.
   */
  public String entry() {
    return entry;
  }

  /**
   * Returns the message for the user: the prompt, the elevator to take,
   * the wait message, or why the request was not served.
   *
   * @return The message; empty while a request is being sent.
   */
  public String message() {
    return message;
  }

  /**
   * Returns the letter of the assigned elevator, to be shown large.
   *
   * @return The letter, or an empty text if no elevator is shown.
   */
  public String elevator() {
    return elevator;
  }

  /**
   * Tells whether the keypad works. It is off while a call is in progress
   * and while a waiting request is being checked.
   *
   * @return True if key presses are served, false if they are ignored.
   */
  public boolean isInputEnabled() {
    return phase != Phase.BUSY;
  }

  /**
   * Adds a digit to the destination. After a result, the first digit
   * clears the screen and starts a new destination. A leading 0 is
   * replaced; a digit beyond the length of the highest floor is ignored.
   *
   * @param digit The digit pressed, 0 to 9.
   * @throws IllegalArgumentException If digit is not between 0 and 9.
   */
  public void pressDigit(final int digit) {
    if (digit < 0 || digit > LARGEST_DIGIT) {
      throw new IllegalArgumentException(
          "A digit is 0 to " + LARGEST_DIGIT + ", was " + digit + ".");
    }
    if (phase == Phase.BUSY) {
      return;
    }
    if (phase == Phase.SHOWING) {
      clear();
    }
    if (entry.equals("0")) {
      entry = "";
    }
    if (entry.length() < maxDigits) {
      entry = entry + digit;
    }
    listener.run();
  }

  /**
   * Removes the last digit of the destination. After a result, it clears
   * the screen instead.
   */
  public void pressDelete() {
    if (phase == Phase.BUSY) {
      return;
    }
    if (phase == Phase.SHOWING) {
      clear();
    } else if (!entry.isEmpty()) {
      entry = entry.substring(0, entry.length() - 1);
    }
    listener.run();
  }

  /**
   * Asks for an elevator to the destination typed. Does nothing if no
   * destination is typed. A floor outside the building or the floor of the
   * screen is refused at once, without calling the service.
   */
  public void pressCall() {
    if (phase == Phase.BUSY || entry.isEmpty()) {
      return;
    }
    cancelPendingClear();
    final AssignmentRequest request;
    try {
      // Only digits, at most three: always a number.
      request = AssignmentRequest.of(
          installationFloor, Integer.parseInt(entry), building);
    } catch (final ElevatorRequestException e) {
      show(e.getMessage(), "");
      return;
    }
    phase = Phase.BUSY;
    message = "";
    elevator = "";
    listener.run();
    caller.call(() -> assignmentService.requestElevator(request),
        this::received, this::failed);
  }

  /** Shows an assigned elevator, or waits and checks the request again. */
  private void received(final AssignmentResult result) {
    if (result.isAssigned()) {
      show("Take elevator " + result.getElevator().orElseThrow() + ".",
          result.getElevator().orElseThrow());
      return;
    }
    message = WAIT_MESSAGE;
    listener.run();
    final String requestId = result.getRequestId();
    scheduler.schedule(STATUS_CHECK_INTERVAL,
        () -> caller.call(() -> assignmentService.checkStatus(requestId),
            this::received, this::failed));
  }

  /** Tells the user why the request was not served. */
  private void failed(final ElevatorRequestException failure) {
    if (failure instanceof ServiceUnavailableException) {
      // The technical details are not for the user at the screen.
      show(NOT_RESPONDING_MESSAGE, "");
    } else {
      show(failure.getMessage(), "");
    }
  }

  /** Shows a result and schedules the clearing of the screen. */
  private void show(final String text, final String letter) {
    phase = Phase.SHOWING;
    message = text;
    elevator = letter;
    pendingClear = scheduler.schedule(RESULT_DISPLAY_TIME, () -> {
      pendingClear = null;
      clear();
      listener.run();
    });
    listener.run();
  }

  /** Makes the screen ready for the next user. */
  private void clear() {
    cancelPendingClear();
    phase = Phase.TYPING;
    entry = "";
    message = PROMPT;
    elevator = "";
  }

  private void cancelPendingClear() {
    if (pendingClear != null) {
      pendingClear.cancel();
      pendingClear = null;
    }
  }
}
