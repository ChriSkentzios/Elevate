package rest;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ElevatorOptionsTest {

    private static String errorOf(String... args) {
        return assertThrows(IllegalArgumentException.class,
                () -> ElevatorOptions.parse(args)).getMessage();
    }

    @Test
    void testDefaultsAreElevatorAWithThreeFloors() {
        ElevatorOptions options = ElevatorOptions.parse(new String[0]);

        assertEquals("A", options.getElevator());
        assertEquals(3, options.getFloors());
        assertEquals(8081, options.getPort());
        assertEquals("http://localhost:8080", options.getCentral());
    }

    @Test
    void testAllOptionsAreRead() {
        ElevatorOptions options = ElevatorOptions.parse(new String[] {
            "--elevator", "C", "--floors", "10", "--port", "9000",
            "--central", "http://192.168.1.5:8080"});

        assertEquals("C", options.getElevator());
        assertEquals(10, options.getFloors());
        assertEquals(9000, options.getPort());
        assertEquals("http://192.168.1.5:8080", options.getCentral());
    }

    @Test
    void testPortFollowsTheLetterWithoutPort() {
        assertEquals(8083, ElevatorOptions.parse(
                new String[] {"--elevator", "C"}).getPort());
        assertEquals(8100, ElevatorOptions.parse(
                new String[] {"--elevator", "T"}).getPort());
    }

    @Test
    void testLowercaseLetterIsAccepted() {
        assertEquals("B", ElevatorOptions.parse(
                new String[] {"--elevator", "b"}).getElevator());
    }

    @Test
    void testLetterOutsideAToTIsRefused() {
        assertEquals("--elevator must be a letter from A to T, got \"U\".",
                errorOf("--elevator", "U"));
        assertEquals("--elevator must be a letter from A to T, got \"AB\".",
                errorOf("--elevator", "AB"));
    }

    @Test
    void testFloorsOutsideCourseLimitsAreRefused() {
        assertEquals("--floors must be between 3 and 200, got 2.",
                errorOf("--floors", "2"));
        assertEquals("--floors must be between 3 and 200, got 201.",
                errorOf("--floors", "201"));
    }

    @Test
    void testFloorsMustBeAWholeNumber() {
        assertEquals("--floors expects a whole number, got \"ten\".",
                errorOf("--floors", "ten"));
    }

    @Test
    void testPortOutsideRangeIsRefused() {
        assertEquals("--port must be between 1 and 65535, got 0.",
                errorOf("--port", "0"));
    }

    @Test
    void testCentralMustBeAnHttpAddress() {
        assertEquals("--central must be an address like"
                        + " http://localhost:8080, got \"localhost:8080\".",
                errorOf("--central", "localhost:8080"));
    }

    @Test
    void testEventsGoOnlyToCentralWithoutEvaluation() {
        ElevatorOptions options = ElevatorOptions.parse(new String[0]);

        assertNull(options.getEvaluation());
        assertEquals(List.of("http://localhost:8080"),
                options.getEventAddresses());
    }

    @Test
    void testEventsGoAlsoToEvaluationWhenGiven() {
        ElevatorOptions options = ElevatorOptions.parse(new String[] {
            "--evaluation", "http://localhost:8090/"});

        assertEquals("http://localhost:8090", options.getEvaluation());
        assertEquals(List.of("http://localhost:8080",
                        "http://localhost:8090"),
                options.getEventAddresses());
    }

    @Test
    void testEvaluationMustBeAnHttpAddress() {
        assertEquals("--evaluation must be an address like"
                        + " http://localhost:8080, got \"8090\".",
                errorOf("--evaluation", "8090"));
    }

    @Test
    void testTrailingSlashOfCentralIsRemoved() {
        assertEquals("http://localhost:8080", ElevatorOptions.parse(
                new String[] {"--central", "http://localhost:8080/"})
                .getCentral());
    }

    @Test
    void testMissingValueIsRefused() {
        assertEquals("Missing value after --floors.", errorOf("--floors"));
    }

    @Test
    void testUnknownArgumentIsRefused() {
        assertEquals("Unknown argument: --elevators",
                errorOf("--elevators", "3"));
    }
}
