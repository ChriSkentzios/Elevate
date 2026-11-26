package elevators.ui;

/**
 * Thrown when an elevator cannot be assigned to a user request.
 */
public class ElevatorRequestException extends Exception {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception with a reason for the user.
   *
   * @param message The reason the request could not be served.
   */
  public ElevatorRequestException(final String message) {
    super(message);
  }

  /**
   * Creates the exception with a reason and the failure behind it.
   *
   * @param message The reason the request could not be served.
   * @param cause The underlying exception.
   */
  public ElevatorRequestException(final String message,
                                  final Throwable cause) {
    super(message, cause);
  }
}
