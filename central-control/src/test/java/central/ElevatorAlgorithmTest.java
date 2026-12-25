package central;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorAlgorithmTest {

    @BeforeEach
    void resetStaticState() {
        ElevatorAvailability.reset();

        while (!WaitingQueue.EmptyQueue()) {
            WaitingQueue.removeRequest();
        }

        for (int i = 0; i < 2; i++) {
            ElevatorAvailability.updatePeople(i, 0);
        }
    }

    @Test
    void calculateArrivalTimeUsesFloorAndRemainingStopsCost() {
        ElevatorAlgorithm algo = new ElevatorAlgorithm(2, 6);

        algo.updateElevatorState(
                0, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        // Χωρίς εκκρεμείς στάσεις: 4 * 1.9 = 7.6 sec
        assertEquals(7.6, algo.calculateArrivalTime(0, 4), 1e-6);

        // Μία εκκρεμής στάση: 7.6 + 4.8 = 12.4 sec
        algo.addPendingStop(0, 2);
        assertEquals(12.4, algo.calculateArrivalTime(0, 4), 1e-6);

        // Στάση εκτός διαδρομής δεν προσθέτει χρόνο
        algo.addPendingStop(0, 5);
        assertEquals(12.4, algo.calculateArrivalTime(0, 4), 1e-6);
    }

    @Test
    void selectsElevatorWithLowerEstimatedArrivalTime() {
        ElevatorAlgorithm algo = new ElevatorAlgorithm(2, 6);

        // Ανελκυστήρας 0: 2 όροφοι * 1.9 + 1 στάση * 4.8 = 8.6 sec
        algo.updateElevatorState(
                0, 1,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING
        );
        algo.addPendingStop(0, 2);

        // Ανελκυστήρας 1: 2 όροφοι * 1.9 = 3.8 sec
        algo.updateElevatorState(
                1, 5,
                ElevatorAlgorithm.Elevator.Direction.DOWN,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING
        );

        assertTrue(ElevatorAvailability.getAvailability(1));

        assertEquals(8.6, algo.calculateArrivalTime(0, 3), 1e-6);
        assertEquals(3.8, algo.calculateArrivalTime(1, 3), 1e-6);

        List<ElevatorAlgorithm.Assignment> assignments =
                algo.requestElevator(3, 0, 101);

        assertEquals(1, assignments.size());
        assertEquals(1, assignments.get(0).getElevator());
        assertEquals(3.8, assignments.get(0).getArrivalTime(), 1e-6);
    }

    @Test
    void failedAssignmentCanRequeueAsWaiting() {
        ElevatorAlgorithm algo = new ElevatorAlgorithm(2, 5);

        algo.updateElevatorState(
                0, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        List<ElevatorAlgorithm.Assignment> assigned =
                algo.requestElevator(1, 4, 201);

        assertEquals(1, assigned.size());
        assertEquals(1, ElevatorAvailability.getPeople(0));

        ElevatorAlgorithm.Assignment.RequestStatus result =
                algo.handleFailedAssignment(0, 1, 4, 201, true);

        assertEquals(
                ElevatorAlgorithm.Assignment.RequestStatus.WAITING,
                result
        );

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertEquals(0, algo.getPendingStopsCount(0));
        assertFalse(WaitingQueue.EmptyQueue());
        assertEquals(201, WaitingQueue.firstRequest().getRequestId());
    }

    @Test
    void failedAssignmentReturnsFailedWhenNotRequeued() {
        ElevatorAlgorithm algo = new ElevatorAlgorithm(2, 5);

        algo.updateElevatorState(
                0, 0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        algo.requestElevator(2, 4, 301);

        ElevatorAlgorithm.Assignment.RequestStatus result =
                algo.handleFailedAssignment(0, 2, 4, 301, false);

        assertEquals(
                ElevatorAlgorithm.Assignment.RequestStatus.FAILED,
                result
        );

        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertEquals(0, algo.getPendingStopsCount(0));
    }
}
