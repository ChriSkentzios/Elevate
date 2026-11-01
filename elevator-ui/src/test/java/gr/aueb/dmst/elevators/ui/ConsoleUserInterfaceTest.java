package gr.aueb.dmst.elevators.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * Drives the whole dialogue with in-memory streams, so no console or
 * typing is needed.
 */
class ConsoleUserInterfaceTest {

    private final BuildingConfiguration building =
        new BuildingConfiguration(0, 3);

    /**
     * @param floor The installation floor.
     * @param typed The lines the user "types".
     * @return Everything the interface printed.
     */
    private String run(final int floor, final String typed)
            throws IOException {
        final BufferedReader in = new BufferedReader(new InputStreamReader(
            new ByteArrayInputStream(typed.getBytes(StandardCharsets.UTF_8)),
            StandardCharsets.UTF_8));
        final ByteArrayOutputStream captured = new ByteArrayOutputStream();
        final PrintStream out =
            new PrintStream(captured, true, StandardCharsets.UTF_8);
        final AssignmentService service = new MockAssignmentService(2);
        new ConsoleUserInterface(floor, building, service, in, out).run();
        return captured.toString(StandardCharsets.UTF_8);
    }

    @Test
    void validDestinationShowsAssignedElevator() throws IOException {
        final String out = run(0, "2\nquit\n");
        assertTrue(out.contains("Take elevator A."), out);
    }

    @Test
    void nonNumericInputShowsHintAndContinues() throws IOException {
        final String out = run(0, "abc\n2\nquit\n");
        assertTrue(out.contains("is not a floor number"), out);
        assertTrue(out.contains("Take elevator"), out);
    }

    @Test
    void outOfRangeFloorShowsRangeMessage() throws IOException {
        final String out = run(0, "9\nquit\n");
        assertTrue(out.contains("out of range"), out);
    }

    @Test
    void sameFloorShowsAlreadyThereMessage() throws IOException {
        final String out = run(1, "1\nquit\n");
        assertTrue(out.contains("already on floor 1"), out);
    }
}
