package elevators.ui;

import java.util.function.Consumer;

/**
 * Runs a call to the assignment service on another thread and hands its
 * outcome back to the thread of the screen.
 *
 * <p>The screen logic calls the service only through this interface, so
 * a slow or silent central system cannot hold up the thread that draws
 * the window. The unit tests pass one that keeps each call until the test
 * runs it, so they can see the screen while a call is still going on.
 */
@FunctionalInterface
public interface BackgroundCaller {

  /**
   * Starts a call and returns at once. Exactly one of the two listeners is
   * told the outcome later, on the thread of the screen.
   *
   * @param call The call to the service.
   * @param onResult Told the result if the call returns one.
   * @param onFailure Told the exception if the call throws one.
   */
  void call(ServiceCall call, Consumer<AssignmentResult> onResult,
            Consumer<ElevatorRequestException> onFailure);

  /** One call to the assignment service. */
  @FunctionalInterface
  interface ServiceCall {

    /**
     * Makes the call.
     *
     * @return The service's answer.
     * @throws ServiceUnavailableException If the service does not answer.
     * @throws ElevatorRequestException If the service refuses the call.
     */
    AssignmentResult call() throws ElevatorRequestException;
  }
}
