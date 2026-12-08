package evaluation.client;

import java.util.List;

/**
 * What the evaluation system asks the central system (sections 2, 3, 7
 * and 8 of docs/rest-api.md). The scenario runner uses this interface, so
 * that its tests can pass a fake central system without a network.
 */
public interface CentralClient {

  /**
   * Asks for the building the central system serves:
   * {@code GET /config}.
   *
   * @return The number of floors and elevators.
   * @throws CentralException If the central system does not answer or
   *     answers something unexpected.
   * @throws InterruptedException If the thread is interrupted.
   */
  BuildingConfig config() throws CentralException, InterruptedException;

  /**
   * Brings the central system, and through it the elevators, back to a
   * clean state: {@code POST /reset}.
   *
   * @throws CentralException If the central system does not answer, or
   *     answers that it or an elevator was not reset.
   * @throws InterruptedException If the thread is interrupted.
   */
  void reset() throws CentralException, InterruptedException;

  /**
   * Sends one passenger's request: {@code POST /requests}.
   *
   * @param startFloor Where the passenger is.
   * @param destinationFloor Where the passenger goes.
   * @return The answer, also when the central system rejects the request
   *     or does not answer.
   * @throws InterruptedException If the thread is interrupted.
   */
  SubmitResult submit(int startFloor, int destinationFloor)
      throws InterruptedException;

  /**
   * Asks for the state of every request: {@code GET /requests}.
   *
   * @return One entry per request.
   * @throws CentralException If the central system does not answer or
   *     answers something unexpected.
   * @throws InterruptedException If the thread is interrupted.
   */
  List<RequestState> requests() throws CentralException, InterruptedException;

  /**
   * The building of the central system.
   *
   * @param floors The number of floors, 0 to floors - 1.
   * @param elevators The number of elevators, A onwards.
   */
  record BuildingConfig(int floors, int elevators) {
  }

  /**
   * The central system's answer to one request.
   *
   * @param httpStatus The status code: 200 if accepted, e.g. 400 or 503 if
   *     rejected, or 0 if no answer arrived.
   * @param requestId The id the central system gave; null if not accepted.
   * @param assigned True if an elevator was assigned at once (ASSIGNED),
   *     false if the request waits (WAITING) or was not accepted.
   * @param elevator The letter of the assigned elevator, or null.
   * @param error Why the request was not accepted, or null.
   */
  record SubmitResult(int httpStatus, String requestId, boolean assigned,
                      String elevator, String error) {

    /**
     * A request that was not accepted.
     *
     * @param httpStatus The status code, or 0 if no answer arrived.
     * @param error Why.
     * @return The result.
     */
    public static SubmitResult rejected(final int httpStatus,
                                        final String error) {
      return new SubmitResult(httpStatus, null, false, null, error);
    }
  }

  /**
   * The state of one request, as {@code GET /requests} gives it.
   *
   * @param requestId The id.
   * @param assigned True if ASSIGNED, false if WAITING.
   * @param elevator The letter of the assigned elevator, or null.
   */
  record RequestState(String requestId, boolean assigned, String elevator) {
  }
}
