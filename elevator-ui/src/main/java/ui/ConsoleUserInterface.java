package gr.aueb.dmst.elevators.ui;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;

/**
 * The text dialogue with the user at one installation floor: read a
 * destination, ask for an elevator, show the result.
 *
 * <p>The streams are passed in rather than taken from {@code System}, so
 * the dialogue can be driven by in-memory streams in the unit tests.
 */
public final class ConsoleUserInterface {

    private final int installationFloor;

    private final BuildingConfiguration building;

    private final AssignmentService assignmentService;

    private final BufferedReader input;

    private final PrintStream output;

    /**
     * @param floor The installation floor of this interface.
     * @param buildingConfig The building's floor bounds.
     * @param service The service that assigns elevators.
     * @param inputReader Where user input is read from.
     * @param outputStream Where prompts and results are written.
     */
    public ConsoleUserInterface(final int floor,
                                final BuildingConfiguration buildingConfig,
                                final AssignmentService service,
                                final BufferedReader inputReader,
                                final PrintStream outputStream) {
        this.installationFloor = floor;
        this.building = buildingConfig;
        this.assignmentService = service;
        this.input = inputReader;
        this.output = outputStream;
    }

    /**
     * Run the dialogue until "quit" or end of input. Bad input is reported
     * and the loop continues.
     *
     * @throws IOException If reading the input fails.
     */
    public void run() throws IOException {
        printWelcome();
        String line;
        while ((line = readPrompt()) != null) {
            final String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.equalsIgnoreCase("quit")
                    || trimmed.equalsIgnoreCase("exit")) {
                break;
            }
            handleLine(trimmed);
        }
        output.println("Goodbye.");
    }

    private void handleLine(final String line) {
        final int destination;
        try {
            destination = parseFloor(line);
        } catch (final ElevatorRequestException e) {
            output.println("  " + e.getMessage());
            return;
        }
        try {
            final AssignmentRequest request = AssignmentRequest.of(
                installationFloor, destination, building);
            final String elevator =
                assignmentService.requestElevator(request);
            output.println("  Take elevator " + elevator + ".");
        } catch (final ElevatorRequestException e) {
            output.println("  " + e.getMessage());
        }
    }

    private int parseFloor(final String line)
            throws ElevatorRequestException {
        try {
            return Integer.parseInt(line);
        } catch (final NumberFormatException e) {
            throw new ElevatorRequestException(
                "\"" + line + "\" is not a floor number. "
                + "Please type a whole number.");
        }
    }

    private void printWelcome() {
        output.println("Elevator interface - floor " + installationFloor
            + " (floors " + building.getLowestFloor() + " to "
            + building.getHighestFloor() + ").");
        output.println("Enter your destination floor, "
            + "or \"quit\" to exit.");
    }

    private String readPrompt() throws IOException {
        output.print("Destination floor> ");
        return input.readLine();
    }
}
