package gr.aueb.dmst.elevators.ui;

/**
 * Stand-in for the central control system while the REST contract is being
 * agreed. Hands out elevators in rotation (A, B, A, ...) so the interface
 * can be developed and tested on its own.
 */
public final class MockAssignmentService implements AssignmentService {

    private static final char FIRST_ELEVATOR_LETTER = 'A';

    private final int elevatorCount;

    private int nextElevatorIndex;

    /**
     * @param numberOfElevators How many elevators to rotate between.
     */
    public MockAssignmentService(final int numberOfElevators) {
        if (numberOfElevators < 1) {
            throw new IllegalArgumentException(
                "Need at least one elevator, was " + numberOfElevators + ".");
        }
        this.elevatorCount = numberOfElevators;
        this.nextElevatorIndex = 0;
    }

    @Override
    public String requestElevator(final AssignmentRequest request)
            throws ElevatorRequestException {
        if (request == null) {
            throw new ElevatorRequestException("No request was provided.");
        }
        final char letter =
            (char) (FIRST_ELEVATOR_LETTER + nextElevatorIndex);
        nextElevatorIndex = (nextElevatorIndex + 1) % elevatorCount;
        return String.valueOf(letter);
    }
}
