package gr.aueb.dmst.elevators.ui;

/**
 * Thrown when an elevator cannot be assigned to a user request.
 */
public class ElevatorRequestException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * @param message The reason the request could not be served.
     */
    public ElevatorRequestException(final String message) {
        super(message);
    }

    /**
     * @param message The reason the request could not be served.
     * @param cause The underlying exception.
     */
    public ElevatorRequestException(final String message,
                                    final Throwable cause) {
        super(message, cause);
    }
}
