package elevators.ui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * Checks the real sleeper without making the tests wait: a zero pause
 * returns at once, and an interrupted thread does not pause at all.
 */
class ThreadSleeperTest {

  @Test
  void zeroPauseReturnsAtOnce() {
    assertDoesNotThrow(() -> new ThreadSleeper().sleep(Duration.ZERO));
  }

  @Test
  void interruptedThreadGetsInterruptedExceptionInsteadOfPausing() {
    Thread.currentThread().interrupt();
    try {
      assertThrows(InterruptedException.class,
          () -> new ThreadSleeper().sleep(Duration.ofMinutes(1)));
      // Thread.sleep clears the interrupt when it throws.
      assertFalse(Thread.currentThread().isInterrupted());
    } finally {
      // Leave the test thread clean even if an assertion failed.
      Thread.interrupted();
    }
  }
}
