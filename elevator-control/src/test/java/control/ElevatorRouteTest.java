package control;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorRouteTest {

    @BeforeEach
    void resetElevators() {
        // Νέοι ανελκυστήρες A και B, όροφοι 0-2, χωρητικότητα 12.
        ElevatorRoute.configure(2, 0, 2, 12);
    }

    private Elevator elevator(String name) {
        return ElevatorRoute.getElevator(name);
    }

    @Test
    void testAssignRouteToElevatorA() {
        ElevatorRoute.assignRoute("A", 0, 2, "R1");

        assertEquals(2, elevator("A").getStops().size());

        assertTrue(elevator("A").getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 0
                        && stop.getPickUp().contains("R1")));

        assertTrue(elevator("A").getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 2
                        && stop.getDropOff().contains("R1")));
    }

    @Test
    void testAssignRouteToElevatorB() {
        ElevatorRoute.assignRoute("B", 1, 2, "R2");

        assertEquals(2, elevator("B").getStops().size());

        assertTrue(elevator("B").getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 1
                        && stop.getPickUp().contains("R2")));

        assertTrue(elevator("B").getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 2
                        && stop.getDropOff().contains("R2")));
    }

    @Test
    void testElevatorNamesAreCaseInsensitive() {
        ElevatorRoute.assignRoute("a", 0, 1, "R3");

        assertEquals(2, elevator("A").getStops().size());
    }

    @Test
    void testUnknownElevator() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "C", 0, 2, "R1"));
    }

    @Test
    void testNullRequestId() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "A", 0, 2, null));
    }

    @Test
    void testBlankRequestId() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "A", 0, 2, " "));
    }

    @Test
    void testInvalidStartFloor() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "A", -1, 2, "R1"));
    }

    @Test
    void testInvalidDestinationFloor() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "A", 0, 3, "R1"));
    }

    @Test
    void testSameStartAndDestination() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "A", 1, 1, "R1"));
    }

    @Test
    void testDuplicateRequestId() {
        ElevatorRoute.assignRoute("A", 0, 2, "R1");

        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "A", 1, 2, "R1"));
    }

    @Test
    void testShowStatus() {
        assertDoesNotThrow(
                () -> ElevatorRoute.showStatus(elevator("A")));
    }

    // -------------------- CONFIGURATION --------------------

    @Test
    void testDefaultElevatorsAreAAndB() {
        assertEquals(List.of("A", "B"), ElevatorRoute.getElevators()
                .stream().map(Elevator::getElevatorName).toList());
    }

    @Test
    void testConfigureFiveElevatorsWithTenFloors() {
        ElevatorRoute.configure(5, 0, 9, 8);

        assertEquals(List.of("A", "B", "C", "D", "E"),
                ElevatorRoute.getElevators().stream()
                        .map(Elevator::getElevatorName).toList());
        assertEquals(9, elevator("E").getMaxFloor());
        assertEquals(8, elevator("E").getCapacity());
    }

    @Test
    void testAssignRouteToConfiguredElevator() {
        ElevatorRoute.configure(5, 0, 9, 8);

        ElevatorRoute.assignRoute("E", 0, 9, "R10");

        assertEquals(2, elevator("E").getStops().size());
    }

    @Test
    void testTwentyElevatorsEndAtT() {
        ElevatorRoute.configure(20, 0, 2, 12);

        assertEquals(20, ElevatorRoute.getElevators().size());
        assertEquals(19, elevator("T").getElevatorId());
    }

    @Test
    void testElevatorNotInConfigurationIsUnknown() {
        ElevatorRoute.configure(3, 0, 2, 12);

        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute(
                        "D", 0, 2, "R1"));
    }

    @Test
    void testTooFewOrTooManyElevatorsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.configure(1, 0, 2, 12));
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.configure(21, 0, 2, 12));
    }

    @Test
    void testInvalidConfigurationKeepsTheElevators() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.configure(3, 5, 5, 12));

        assertEquals(2, ElevatorRoute.getElevators().size());
    }

    @Test
    void testConfigureSingleKeepsOnlyThatElevator() {
        Elevator created = ElevatorRoute.configureSingle("C", 0, 9, 12);

        assertEquals(List.of(created), ElevatorRoute.getElevators());
        assertEquals("C", created.getElevatorName());
        assertEquals(2, created.getElevatorId());
        assertEquals(9, created.getMaxFloor());

        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.assignRoute("A", 0, 2, "R1"));
    }

    @Test
    void testInvalidSingleConfigurationKeepsTheElevators() {
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.configureSingle("U", 0, 9, 12));
        assertThrows(IllegalArgumentException.class,
                () -> ElevatorRoute.configureSingle("C", 5, 5, 12));

        assertEquals(2, ElevatorRoute.getElevators().size());
    }
}
