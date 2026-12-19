package elevators.ui;

/**
 * Thrown when the service answers but cannot take a new request now,
 * because too many requests are already waiting (HTTP 503 from the
 * central system). Unlike {@link ServiceUnavailableException}, the service
 * works, so the message is for the user: try again in a moment.
 */
public class ServiceBusyException extends ElevatorRequestException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception with a message for the user.
   *
   * @param message What to tell the user at the screen.
   */
  public ServiceBusyException(final String message) {
    super(message);
  }
}
