package central;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ElevatorAlgorithmTest {

    private ElevatorAlgorithm algorithm;

    @BeforeEach
    void setUp() {
        algorithm = new ElevatorAlgorithm();

        // Η ουρά είναι κοινή (static): άδεια πριν από κάθε test.
        while (!WaitingQueue.EmptyQueue()) {
            WaitingQueue.removeRequest();
        }

        ElevatorAvailability.updatePeople(0, 0);
        ElevatorAvailability.updatePeople(1, 0);
    }

    @Test
    void shouldAcceptLargestBuilding() {

        ElevatorAlgorithm building = new ElevatorAlgorithm(20, 200);

        assertEquals(20, building.getElevatorCount());
        assertEquals(200, building.getFloorCount());
        assertDoesNotThrow(() -> building.updateElevatorState(19, 199,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE));
    }

    @Test
    void shouldRejectBuildingOutsideLimits() {

        assertThrows(IllegalArgumentException.class, () -> new ElevatorAlgorithm(1, 3));
        assertThrows(IllegalArgumentException.class, () -> new ElevatorAlgorithm(21, 3));
        assertThrows(IllegalArgumentException.class, () -> new ElevatorAlgorithm(2, 2));
        assertThrows(IllegalArgumentException.class, () -> new ElevatorAlgorithm(2, 201));
    }

    @Test
    void shouldServeWaitingRequestBeforeNewOne() {

        algorithm.updateElevatorState(0, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE);

        // Γεμάτος ανελκυστήρας: το αίτημα 200 περιμένει στην ουρά.
        ElevatorAvailability.updatePeople(0, 12);
        assertTrue(algorithm.requestElevator(0, 2, 200).isEmpty());

        // Ελευθερώνεται μία θέση, και έρχεται νέο αίτημα.
        ElevatorAvailability.updatePeople(0, 11);
        List<ElevatorAlgorithm.Assignment> result =
                algorithm.requestElevator(1, 2, 201);

        // Πρώτα εξυπηρετείται αυτό που περίμενε· το νέο μπαίνει στην ουρά.
        assertEquals(1, result.size());
        assertEquals(200, result.get(0).getRequestId());
        assertEquals(1, WaitingQueue.getQueuePosition(201));
    }

    @Test
    void shouldUpdateElevatorState() {

        algorithm.updateElevatorState(
                0,
                1,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING
        );

        assertEquals(1, algorithm.getCurrentFloor(0));

        assertEquals(
                ElevatorAlgorithm.Elevator.Direction.UP,
                algorithm.getDirection(0)
        );

        assertEquals(
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                algorithm.getStatus(0)
        );
    }

    @Test
    void shouldCalculateArrivalTimeForIdleElevator() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        double result = algorithm.calculateArrivalTime(0, 2);

        assertEquals(3.743, result, 0.0001);
    }

    @Test
    void shouldCalculateArrivalTimeWhenMovingUp() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING
        );

        double result = algorithm.calculateArrivalTime(0, 2);

        assertEquals(3.743, result, 0.0001);
    }

    @Test
    void shouldCalculateArrivalTimeWhenMovingDown() {

        algorithm.updateElevatorState(
                0,
                2,
                ElevatorAlgorithm.Elevator.Direction.DOWN,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING
        );

        double result = algorithm.calculateArrivalTime(0, 0);

        assertEquals(3.743, result, 0.0001);
    }

    @Test
    void shouldCalculateTimeWhenElevatorMustReverseDirection() {

        algorithm.updateElevatorState(
                0,
                2,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING
        );

        double result = algorithm.calculateArrivalTime(0, 0);

        assertEquals(3.743, result, 0.001);
    }

    @Test
    void shouldSelectNearestElevator() {

        algorithm.updateElevatorState(
                0, 2,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        algorithm.updateElevatorState(
                1, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );
        
        List<ElevatorAlgorithm.Assignment> result =
                algorithm.requestElevator(0, 2, 100);

        assertEquals(1, result.size());
        assertEquals(1, result.get(0).getElevator());
        assertEquals(100, result.get(0).getRequestId());
        assertEquals(0, result.get(0).getStartfloor());
        assertEquals(2, result.get(0).getDestfloor());
    }

    @Test
    void shouldSplitRequestsBetweenEqualElevators() {

        // Και οι δύο ακίνητοι στον όροφο 0, όπως ξεκινά το κεντρικό.
        for (int i = 0; i < 2; i++) {
            algorithm.updateElevatorState(i, 0,
                    ElevatorAlgorithm.Elevator.Direction.IDLE,
                    ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE);
        }

        // Ίδιος χρόνος άφιξης: ο δεύτερος επιβάτης πηγαίνει στον άδειο B.
        assertEquals(0, algorithm.requestElevator(0, 2, 102).get(0).getElevator());
        assertEquals(1, algorithm.requestElevator(0, 2, 103).get(0).getElevator());
        assertEquals(1, ElevatorAvailability.getPeople(0));
        assertEquals(1, ElevatorAvailability.getPeople(1));
    }

    @Test
    void shouldPreferNearerElevatorEvenIfBusier() {

        algorithm.updateElevatorState(0, 2,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE);
        algorithm.updateElevatorState(1, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE);
        ElevatorAvailability.updatePeople(0, 5);

        // Ο χρόνος άφιξης μετρά πρώτος· οι επιβάτες μόνο σε ισοπαλία.
        assertEquals(0, algorithm.requestElevator(2, 0, 104).get(0).getElevator());
    }

    @Test
    void shouldReserveElevatorCapacityAfterAssignment() {

        algorithm.updateElevatorState(
                0, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        algorithm.requestElevator(0, 2, 101);

        assertEquals(1, ElevatorAvailability.getPeople(0));
    }

    @Test
    void shouldRejectSameStartAndDestinationFloor() {

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.requestElevator(1, 1, 102));
    }

    @Test
    void shouldRejectInvalidFloor() {

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.requestElevator(-1, 2, 103));

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.requestElevator(0, 3, 104));
    }

    @Test
    void shouldRejectInvalidElevatorIndex() {

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.calculateArrivalTime(2, 0));
    }

    @Test
    void shouldRejectNullDirection() {

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.updateElevatorState(
                        0, 1, null,
                        ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
                ));
    }

    @Test
    void shouldRejectNullStatus() {

        assertThrows(IllegalArgumentException.class,
                () -> algorithm.updateElevatorState(
                        0, 1,
                        ElevatorAlgorithm.Elevator.Direction.IDLE,
                        null
                ));
    }
}
