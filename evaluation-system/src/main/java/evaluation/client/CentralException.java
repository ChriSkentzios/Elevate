package evaluation.client;

/**
 * The central system did not answer, or answered something that the
 * evaluation cannot go on with. The message says what happened, in words
 * that can be shown to the user.
 */
public final class CentralException extends Exception {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message What happened.
   */
  public CentralException(final String message) {
    super(message);
  }

  /**
   * Creates the exception with its cause.
   *
   * @param message What happened.
   * @param cause The failure behind it.
   */
  public CentralException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
