package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * Checks on which threads the real caller makes a call and tells its
 * outcome. The Swing event dispatch thread exists without a screen too,
 * so no window is opened.
 *
 * <p>Each test waits for the outcome with a latch. Its time limit is only
 * a safety net, so that a broken caller fails the test instead of hanging
 * the build; a working caller never comes near it.
 */
class SwingWorkerCallerTest {

  private static final long SAFETY_LIMIT_SECONDS = 10;

  /** True while the call ran on the event dispatch thread. */
  private final AtomicBoolean callOnEdt = new AtomicBoolean(true);

  /** True while the outcome was told on the event dispatch thread. */
  private final AtomicBoolean outcomeOnEdt = new AtomicBoolean(false);

  private final AtomicReference<AssignmentResult> result =
      new AtomicReference<>();

  private final AtomicReference<ElevatorRequestException> failure =
      new AtomicReference<>();

  private final CountDownLatch told = new CountDownLatch(1);

  /**
   * Makes the call through a real caller and waits until its outcome has
   * been told.
   *
   * @param call The call to make.
   */
  private void callAndWait(final BackgroundCaller.ServiceCall call)
      throws InterruptedException {
    new SwingWorkerCaller().call(() -> {
      callOnEdt.set(SwingUtilities.isEventDispatchThread());
      return call.call();
    }, answer -> {
        outcomeOnEdt.set(SwingUtilities.isEventDispatchThread());
        result.set(answer);
        told.countDown();
      }, exception -> {
        outcomeOnEdt.set(SwingUtilities.isEventDispatchThread());
        failure.set(exception);
        told.countDown();
      });
    assertTrue(told.await(SAFETY_LIMIT_SECONDS, TimeUnit.SECONDS),
        "The outcome was never told.");
  }

  @Test
  void callRunsAwayFromTheEventDispatchThread() throws InterruptedException {
    callAndWait(() -> AssignmentResult.assigned("R-000001", "A"));
    assertFalse(callOnEdt.get());
  }

  @Test
  void resultIsToldOnTheEventDispatchThread() throws InterruptedException {
    callAndWait(() -> AssignmentResult.assigned("R-000001", "A"));
    assertTrue(outcomeOnEdt.get());
    assertEquals("A", result.get().getElevator().orElseThrow());
    assertNull(failure.get());
  }

  @Test
  void failureOfTheServiceIsToldAsItIsOnTheEventDispatchThread()
      throws InterruptedException {
    final ServiceUnavailableException down = new ServiceUnavailableException(
        "down", new IOException("Connection refused"));
    callAndWait(() -> {
      throw down;
    });
    assertTrue(outcomeOnEdt.get());
    assertSame(down, failure.get());
    assertNull(result.get());
  }

  @Test
  void unexpectedRuntimeFailureIsToldAsServiceUnavailable()
      throws InterruptedException {
    final IllegalStateException bug = new IllegalStateException("bug");
    callAndWait(() -> {
      throw bug;
    });
    assertInstanceOf(ServiceUnavailableException.class, failure.get());
    assertSame(bug, failure.get().getCause());
  }

  @Test
  void interruptWhileReadingTheOutcomeIsToldAsServiceUnavailable() {
    try {
      SwingWorkerCaller.deliver(new InterruptedFuture(), result::set,
          failure::set);
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      // Clear the flag so that later tests start on a clean thread.
      Thread.interrupted();
    }
    assertInstanceOf(ServiceUnavailableException.class, failure.get());
    assertInstanceOf(InterruptedException.class, failure.get().getCause());
    assertNull(result.get());
  }

  @Test
  void refusalIsHandedOnAsItIs() {
    final ElevatorRequestException refusal =
        new ElevatorRequestException("Floor 2 is closed.");
    assertSame(refusal, SwingWorkerCaller.failureOf(refusal));
  }

  @Test
  void errorIsThrownAgainInsteadOfHandedOn() {
    final AssertionError error = new AssertionError("broken");
    assertSame(error, assertThrows(AssertionError.class,
        () -> SwingWorkerCaller.failureOf(error)));
  }

  /**
   * A finished call whose outcome cannot be read because the thread is
   * interrupted: a case the real caller never meets, since it reads the
   * outcome only once the call is over.
   */
  private static final class InterruptedFuture
      implements Future<AssignmentResult> {

    @Override
    public AssignmentResult get() throws InterruptedException {
      throw new InterruptedException();
    }

    @Override
    public AssignmentResult get(final long timeout, final TimeUnit unit)
        throws InterruptedException {
      throw new InterruptedException();
    }

    @Override
    public boolean cancel(final boolean mayInterruptIfRunning) {
      return false;
    }

    @Override
    public boolean isCancelled() {
      return false;
    }

    @Override
    public boolean isDone() {
      return true;
    }
  }
}
