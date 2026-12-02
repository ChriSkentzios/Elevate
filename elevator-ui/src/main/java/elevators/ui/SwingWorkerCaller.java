package elevators.ui;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

/**
 * The real {@link BackgroundCaller}: makes each call on a worker thread of
 * a {@link SwingWorker} and hands the outcome to the Swing event dispatch
 * thread, so that a slow central system never freezes the window.
 *
 * <p>A failure the service was not expected to throw, such as an
 * {@link IllegalStateException}, is handed on as a
 * {@link ServiceUnavailableException}. The console would end on it, but in
 * the window the keypad would stay off for good; this way the user is told
 * that the system does not respond and can try again. An {@link Error} is
 * not handed on but thrown again.
 */
public final class SwingWorkerCaller implements BackgroundCaller {

  /**
   * Starts the call on a worker thread and returns at once. The listener
   * is told the outcome on the event dispatch thread.
   *
   * @param call The call to the service.
   * @param onResult Told the result if the call returns one.
   * @param onFailure Told the exception if the call throws one.
   */
  @Override
  public void call(final ServiceCall call,
                   final Consumer<AssignmentResult> onResult,
                   final Consumer<ElevatorRequestException> onFailure) {
    new Worker(call, onResult, onFailure).execute();
  }

  /**
   * Turns what a call threw into the failure the screen is told.
   *
   * @param cause What the call threw.
   * @return The exception itself if the service may throw it, otherwise a
   *     service failure with it as the cause.
   * @throws Error If the call threw one; it is not a failure of the service.
   */
  static ElevatorRequestException failureOf(final Throwable cause) {
    if (cause instanceof ElevatorRequestException failure) {
      return failure;
    }
    if (cause instanceof Error error) {
      throw error;
    }
    return new ServiceUnavailableException(
        "The service failed unexpectedly.", cause);
  }

  /**
   * Tells one listener the outcome of a call that has finished.
   *
   * @param finished The call; it must be done, so reading it does not
   *     wait.
   * @param onResult Told the result if the call returned one.
   * @param onFailure Told the failure if the call threw, or if the thread
   *     was interrupted while reading the outcome; the thread then stays
   *     interrupted.
   */
  static void deliver(final Future<AssignmentResult> finished,
                      final Consumer<AssignmentResult> onResult,
                      final Consumer<ElevatorRequestException> onFailure) {
    final AssignmentResult result;
    try {
      result = finished.get();
    } catch (final ExecutionException e) {
      onFailure.accept(failureOf(e.getCause()));
      return;
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      onFailure.accept(new ServiceUnavailableException(
          "Interrupted while reading the outcome of the call.", e));
      return;
    }
    onResult.accept(result);
  }

  /** One call: doInBackground on a worker thread, done on the EDT. */
  private static final class Worker
      extends SwingWorker<AssignmentResult, Void> {

    private final ServiceCall call;

    private final Consumer<AssignmentResult> onResult;

    private final Consumer<ElevatorRequestException> onFailure;

    Worker(final ServiceCall serviceCall,
           final Consumer<AssignmentResult> resultListener,
           final Consumer<ElevatorRequestException> failureListener) {
      this.call = serviceCall;
      this.onResult = resultListener;
      this.onFailure = failureListener;
    }

    @Override
    protected AssignmentResult doInBackground()
        throws ElevatorRequestException {
      return call.call();
    }

    @Override
    protected void done() {
      // The work is over when done() runs, so reading it does not wait.
      deliver(this, onResult, onFailure);
    }
  }
}
