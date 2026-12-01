package control;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorRouteTest {

    @BeforeEach
    void resetElevators() {
        AReset();
        BReset();
    }

    private void AReset() {
        ElevatorRoute.A = new Elevator("A", 0, 2, 12);
    }

    private void BReset() {
        ElevatorRoute.B = new Elevator("B", 0, 2, 12);
    }

    @Test
    void testAssignRouteToElevatorA() {
        ElevatorRoute.assignRoute("A", 0, 2, "R1");

        assertEquals(2, ElevatorRoute.A.getStops().size());

        assertTrue(ElevatorRoute.A.getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 0
                        && stop.getPickUp().contains("R1")));

        assertTrue(ElevatorRoute.A.getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 2
                        && stop.getDropOff().contains("R1")));
    }

    @Test
    void testAssignRouteToElevatorB() {
        ElevatorRoute.assignRoute("B", 1, 2, "R2");

        assertEquals(2, ElevatorRoute.B.getStops().size());

        assertTrue(ElevatorRoute.B.getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 1
                        && stop.getPickUp().contains("R2")));

        assertTrue(ElevatorRoute.B.getStops().stream()
                .anyMatch(stop -> stop.getFloor() == 2
                        && stop.getDropOff().contains("R2")));
    }

    @Test
    void testElevatorNamesAreCaseInsensitive() {
        ElevatorRoute.assignRoute("a", 0, 1, "R3");

        assertEquals(2, ElevatorRoute.A.getStops().size());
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
                () -> ElevatorRoute.showStatus(ElevatorRoute.A));
    }
}
