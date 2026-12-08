package evaluation.run;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock for the tests that moves only when the test moves it. */
public final class MutableClock extends Clock {

  private long millis;

  /**
   * Creates the clock.
   *
   * @param startMillis Its time, in ms since 1970.
   */
  public MutableClock(final long startMillis) {
    this.millis = startMillis;
  }

  /**
   * Moves the clock forward.
   *
   * @param ms How far.
   */
  public void advance(final long ms) {
    millis += ms;
  }

  @Override
  public long millis() {
    return millis;
  }

  @Override
  public Instant instant() {
    return Instant.ofEpochMilli(millis);
  }

  @Override
  public ZoneId getZone() {
    return ZoneOffset.UTC;
  }

  @Override
  public Clock withZone(final ZoneId zone) {
    return this;
  }
}
