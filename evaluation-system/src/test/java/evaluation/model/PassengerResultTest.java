package evaluation.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PassengerResultTest {

  private static final PassengerRequest PASSENGER =
      new PassengerRequest("P001", 0, 0, 4);

  @Test
  void completedTripHasAllTimes() {
    final PassengerResult result = new PassengerResult(PASSENGER, 200, "1",
        "A", 100, 120L, 6330L, 19940L);

    assertTrue(result.isAccepted());
    assertTrue(result.isCompleted());
    assertEquals(6230.0, result.waitingMs());
    assertEquals(13610.0, result.travelMs());
    assertEquals(19840.0, result.totalMs());
    assertEquals("P001", result.evaluated().getId());
  }

  @Test
  void tripInProgressHasOnlyTheWait() {
    final PassengerResult result = new PassengerResult(PASSENGER, 200, "1",
        "A", 0, 0L, 5000L, null);

    assertFalse(result.isCompleted());
    assertEquals(5000.0, result.waitingMs());
    assertNull(result.travelMs());
    assertNull(result.totalMs());
  }

  @Test
  void rejectedRequestIsNotAccepted() {
    final PassengerResult result = new PassengerResult(PASSENGER, 503, null,
        null, 0, null, null, null);

    assertFalse(result.isAccepted());
    assertFalse(result.isCompleted());
    assertNull(result.waitingMs());
  }

  @Test
  void passengerIsRequired() {
    assertThrows(IllegalArgumentException.class, () ->
        new PassengerResult(null, 200, "1", "A", 0, null, null, null));
  }
}
