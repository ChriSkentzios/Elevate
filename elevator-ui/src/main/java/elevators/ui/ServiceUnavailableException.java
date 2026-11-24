package elevators.ui;

/**
 * Thrown when the assignment service itself could not be reached or did
 * not answer, as opposed to refusing a request for a reason the user can
 * act on. The cause is the underlying failure, e.g. a lost connection.
 */
public class ServiceUnavailableException extends ElevatorRequestException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception for a failed call to the service.
   *
   * @param message What failed, for logs and developers.
   * @param cause The underlying failure.
   */
  public ServiceUnavailableException(final String message,
                                     final Throwable cause) {
    super(message, cause);
  }
}
