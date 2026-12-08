package evaluation.model;

/**
 * What happened to one passenger of a scenario: the central system's
 * answer and the times of the request.
 *
 * <p>All times are in milliseconds from the start of the scenario. A time
 * is null when that moment never came, e.g. the passenger was never picked
 * up before the time limit.
 *
 * @param passenger The passenger of the scenario.
 * @param httpStatus The status code of the central system's answer to
 *     POST /requests: 200 if it accepted the request, e.g. 400 or 503 if
 *     it rejected it, or 0 if no answer arrived.
 * @param requestId The request id the central system gave, or null if it
 *     did not accept the request.
 * @param elevator The letter of the elevator that served the passenger,
 *     or null if none was assigned.
 * @param createdMs When the request was sent to the central system.
 * @param assignedMs When the central system assigned an elevator, or
 *     null.
 * @param pickedUpMs When the passenger got in, or null.
 * @param droppedOffMs When the passenger got out at the destination, or
 *     null.
 */
public record PassengerResult(PassengerRequest passenger, int httpStatus,
                              String requestId, String elevator,
                              long createdMs, Long assignedMs,
                              Long pickedUpMs, Long droppedOffMs) {

  /** The status code of an accepted request. */
  public static final int HTTP_OK = 200;

  /**
   * Checks the passenger is given.
   *
   * @throws IllegalArgumentException If the passenger is missing.
   */
  public PassengerResult {
    if (passenger == null) {
      throw new IllegalArgumentException("Passenger must be given");
    }
  }

  /**
   * Tells whether the central system accepted the request.
   *
   * @return True if it answered 200 with a request id.
   */
  public boolean isAccepted() {
    return httpStatus == HTTP_OK && requestId != null;
  }

  /**
   * Tells whether the passenger reached the destination.
   *
   * @return True if the request was accepted and the passenger got out.
   */
  public boolean isCompleted() {
    return isAccepted() && droppedOffMs != null && pickedUpMs != null;
  }

  /**
   * The times of the request in the shape of the team's
   * {@link EvaluatedRequest}, which computes the waiting and travel
   * times.
   *
   * @return The request's times; the id is the passenger's id in the
   *     scenario.
   */
  public EvaluatedRequest evaluated() {
    return new EvaluatedRequest(passenger.getRequestId(), createdMs,
        toDouble(assignedMs), toDouble(pickedUpMs), toDouble(droppedOffMs));
  }

  /**
   * Time from the request to getting in.
   *
   * @return In ms, or null if the passenger was never picked up.
   */
  public Double waitingMs() {
    return evaluated().waitingTime();
  }

  /**
   * Time inside the elevator.
   *
   * @return In ms, or null if the trip did not finish.
   */
  public Double travelMs() {
    return evaluated().travelTime();
  }

  /**
   * Time from the request to getting out at the destination.
   *
   * @return In ms, or null if the trip did not finish.
   */
  public Double totalMs() {
    if (droppedOffMs == null) {
      return null;
    }
    return (double) (droppedOffMs - createdMs);
  }

  private static Double toDouble(final Long value) {
    return (value == null) ? null : value.doubleValue();
  }
}
