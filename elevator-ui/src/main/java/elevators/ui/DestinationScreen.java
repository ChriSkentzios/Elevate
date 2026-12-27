package elevators.ui;

import java.time.Duration;
import java.util.Objects;

/**
 * What the graphical interface at one installation floor shows and does,
 * without any Swing: the user types the destination floor, presses Go
 * or Enter, and is shown the letter of the elevator to take. There are
 * no buttons for the floors or the digits: the floor is typed, as in the
 * console.
 *
 * <p>It behaves as {@link ConsoleUserInterface} does and shows the same
 * messages. If no elevator is free, the user is asked to wait and the
 * status of the request is checked {@link #STATUS_CHECK_INTERVAL} after
 * each answer, for as long as it takes; the input stays off meanwhile,
 * because the same user is still at the screen. If the service does not
 * answer, the user is told so, the destination stays on the screen and
 * pressing Go again tries again. While a request waits, a status check
 * that goes unanswered is tried again at the next interval; only after
 * {@link ConsoleUserInterface#MAX_FAILED_STATUS_CHECKS} unanswered checks
 * in a row is the user told that the system is not responding. The
 * request code is never shown.
 *
 * <p>While an assigned elevator is shown, Go or Enter again without
 * typing does nothing, so one user never asks twice for the same trip.
 * After a refusal or "not responding", Go again tries again.
 *
 * <p>The {@link #instruction()} is separate from the {@link #message()},
 * so it stays in place after a refusal, when the user has to type again.
 *
 * <p>{@link #RESULT_DISPLAY_TIME} after a result the screen clears for the
 * next user. Typing before then clears it at once, so the next user never
 * has to wait for it.
 *
 * <p>The service is never called from here: every call goes through the
 * {@link BackgroundCaller}, and every pause through the {@link Scheduler}.
 * The unit tests give both as fakes, so the whole behaviour is tested
 * without a screen, threads or real waiting.
 *
 * <p>Not thread-safe. Every method, and every listener given to the caller
 * and the scheduler, must run on one thread: in the window, the Swing
 * event dispatch thread. At most one call is in progress at a time,
 * because the input is off until its outcome arrives.
 */
public final class DestinationScreen {

  /** How long to wait after an answer before checking a waiting request. */
  static final Duration STATUS_CHECK_INTERVAL =
      ConsoleUserInterface.STATUS_CHECK_INTERVAL;

  /** How long a result stays on the screen if no key is pressed. */
  static final Duration RESULT_DISPLAY_TIME = Duration.ofSeconds(10);

  /** Tells the user what to do; shown whenever a floor can be typed. */
  static final String INSTRUCTION = "Type your floor and press Enter";

  /** The same text as the console shows, without its indent. */
  static final String WAIT_MESSAGE =
      "No elevator is free right now. Please wait...";

  /** The same text as the console shows, without its indent. */
  static final String NOT_RESPONDING_MESSAGE =
      "The elevator system is not responding. Please try again.";

  /**
   * The most characters the entry field takes: more than any floor
   * number needs, and few enough that every number fits an int.
   */
  static final int MAX_ENTRY_LENGTH = 9;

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

  private Phase phase = Phase.TYPING;

  /** The text typed so far, as typed; empty if none. */
  private String entry = "";

  private String message = "";

  /** The letter of the assigned elevator; empty if none is shown. */
  private String elevator = "";

  /** Status checks in a row of the waiting request that went unanswered. */
  private int failedStatusChecks;

  /** Clears a shown result; null if no clearing is scheduled. */
  private Scheduler.Cancellable pendingClear;

  /**
   * Creates the screen of one installation floor.
   *
   * @param floor The installation floor of this screen.
   * @param buildingConfig The building's floor bounds.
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
   * @return The text as typed, or an empty text if none is typed.
   */
  public String entry() {
    return entry;
  }

  /**
   * Returns the instruction that tells the user what to do. It is not
   * shown while the input is off, nor while an assigned elevator is shown,
   * so that it does not ask a user who is served to type again.
   *
   * @return The instruction, or an empty text if it is not shown.
   */
  public String instruction() {
    return phase == Phase.BUSY || isShowingElevator() ? "" : INSTRUCTION;
  }

  /**
   * Returns the message for the user: the elevator to take, the wait
   * message, or why the request was not served.
   *
   * @return The message; empty while the user types and while a request is
   *     being sent.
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
   * Tells whether the entry and Go work. They are off while a call is in
   * progress and while a waiting request is being checked.
   *
   * @return True if typing and Go are served, false if they are ignored.
   */
  public boolean isInputEnabled() {
    return phase != Phase.BUSY;
  }

  /**
   * Tells whether a result or a message is shown until the screen clears.
   * The window then selects the text typed, so the next user's typing
   * replaces it.
   *
   * @return True while a result is shown.
   */
  public boolean isShowingResult() {
    return phase == Phase.SHOWING;
  }

  /**
   * Takes the text now typed as the destination. While a result is shown,
   * typing clears the screen and starts a new destination. Ignored while
   * a call is in progress.
   *
   * @param text Everything typed in the entry, not only the last key.
   */
  public void type(final String text) {
    Objects.requireNonNull(text, "text");
    if (phase == Phase.BUSY) {
      return;
    }
    if (phase == Phase.SHOWING) {
      clear();
    }
    entry = text;
    listener.run();
  }

  /**
   * Asks for an elevator to the destination typed (Go or Enter). Spaces
   * around it are ignored, and nothing happens if nothing else is typed.
   * Text that is not a whole number, a floor outside the building and the
   * floor of the screen are refused at once, with the console's messages,
   * without calling the service. While an assigned elevator is shown, Go
   * or Enter again without typing is ignored: the same destination would
   * be asked for a second time, maybe from another elevator.
   */
  public void submit() {
    final String typed = entry.trim();
    if (phase == Phase.BUSY || typed.isEmpty() || isShowingElevator()) {
      return;
    }
    cancelPendingClear();
    final AssignmentRequest request;
    try {
      request = AssignmentRequest.of(installationFloor,
          ConsoleUserInterface.parseFloor(typed), building);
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
    failedStatusChecks = 0;
    message = WAIT_MESSAGE;
    listener.run();
    scheduleStatusCheck(result.getRequestId());
  }

  /** Checks the waiting request after {@link #STATUS_CHECK_INTERVAL}. */
  private void scheduleStatusCheck(final String requestId) {
    scheduler.schedule(STATUS_CHECK_INTERVAL,
        () -> caller.call(() -> assignmentService.checkStatus(requestId),
            this::received,
            failure -> statusCheckFailed(requestId, failure)));
  }

  /**
   * Checks the waiting request again if the service did not answer and
   * the limit of unanswered checks is not reached; otherwise tells the
   * user why the request was not served.
   */
  private void statusCheckFailed(final String requestId,
                                 final ElevatorRequestException failure) {
    if (failure instanceof ServiceUnavailableException) {
      failedStatusChecks++;
      if (failedStatusChecks
          < ConsoleUserInterface.MAX_FAILED_STATUS_CHECKS) {
        scheduleStatusCheck(requestId);
        return;
      }
    }
    failed(failure);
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
    message = "";
    elevator = "";
  }

  /** Tells whether an assigned elevator is shown until the screen clears. */
  private boolean isShowingElevator() {
    return phase == Phase.SHOWING && !elevator.isEmpty();
  }

  private void cancelPendingClear() {
    if (pendingClear != null) {
      pendingClear.cancel();
      pendingClear = null;
    }
  }
}
