package central;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ElevatorAlgorithmTest {

    private ElevatorAlgorithm algorithm;

    @BeforeEach
    void setUp() {

        // Καθαρισμός στατικής ουράς
        while (!WaitingQueue.EmptyQueue()) {
            WaitingQueue.removeRequest();
        }

        // Επαναφορά χωρητικότητας
        ElevatorAvailability.updatePeople(0, 0);
        ElevatorAvailability.updatePeople(1, 0);

        algorithm = new ElevatorAlgorithm(2, 10);
    }

    // 1. Έλεγχος αρχικοποίησης
    @Test
    void initializesCorrectly() {

        assertEquals(2, algorithm.getElevatorCount());
        assertEquals(10, algorithm.getFloorCount());
    }

    // 2. Υπολογισμός χρόνου με βάση ορόφους και στάσεις
    @Test
    void calculateArrivalTimeUsesFloorAndRemainingStopsCost() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(2)
        );

        double arrivalTime = algorithm.calculateArrivalTime(0, 4);

        // 4 όροφοι * 1.9 + 1 στάση * 4.8
        assertEquals(12.4, arrivalTime, 0.001);
    }

    // 3. Υπολογισμός χρόνου σε κίνηση προς τα κάτω
    @Test
    void calculateArrivalTimeWhenMovingDown() {

        algorithm.updateElevatorState(
                0,
                4,
                ElevatorAlgorithm.Elevator.Direction.DOWN,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(2)
        );

        double arrivalTime = algorithm.calculateArrivalTime(0, 1);

        // 3 όροφοι * 1.9 + 1 στάση * 4.8
        assertEquals(10.5, arrivalTime, 0.001);
    }

    // 4. Έλεγχος αλλαγής κατεύθυνσης και επιστροφής
    @Test
    void calculateArrivalTimeIncludesReturnRoute() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(9)
        );

        double arrivalTime = algorithm.calculateArrivalTime(0, 0);

        // 9 όροφοι προς τα πάνω και 9 προς τα κάτω
        // + μία στάση στον 9ο
        assertEquals(39.0, arrivalTime, 0.001);
    }

    // 5. ΚΡΙΣΙΜΟ TEST ΕΡΓΑΣΙΑΣ 6
    // Ο Α κινείται από το ισόγειο στον 9ο.
    // Ο Β είναι ελεύθερος στον 1ο.
    // Νέο αίτημα από το ισόγειο.
    @Test
    void selectsFreeElevatorInsteadOfBusyElevatorWithWrongZeroArrivalTime() {

        // Α: Ισόγειο -> 9ος
        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(9)
        );

        // Β: Ελεύθερος στον 1ο
        algorithm.updateElevatorState(
                1,
                1,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE,
                List.of()
        );

        double elevatorA =
                algorithm.calculateArrivalTime(0, 0);

        double elevatorB =
                algorithm.calculateArrivalTime(1, 0);

        // Ο Α πρέπει να ολοκληρώσει τη διαδρομή του και να επιστρέψει.
        assertEquals(39.0, elevatorA, 0.001);

        // Ο Β απέχει έναν όροφο.
        assertEquals(1.9, elevatorB, 0.001);

        // Δημιουργία νέου αιτήματος
        List<ElevatorAlgorithm.Assignment> assignments =
                algorithm.requestElevator(0, 2, 100);

        assertEquals(1, assignments.size());

        ElevatorAlgorithm.Assignment assignment =
                assignments.get(0);

        // Πρέπει να επιλεγεί ο Β.
        assertEquals(1, assignment.getElevator());

        assertEquals(1.9, assignment.getArrivalTime(), 0.001);
        assertEquals(100, assignment.getRequestId());
    }

    // 6. Έλεγχος καταχώρισης εκκρεμών στάσεων
    @Test
    void addsAndRemovesPendingStops() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        algorithm.addPendingStop(0, 2);
        algorithm.addPendingStop(0, 4);

        assertEquals(2, algorithm.getPendingStopsCount(0));

        algorithm.removePendingStop(0, 2);

        assertEquals(1, algorithm.getPendingStopsCount(0));
    }

    // 7. Έλεγχος ενημέρωσης στάσεων από REST
    @Test
    void updateElevatorStateUpdatesPendingStopsFromRest() {

        algorithm.updateElevatorState(
                0,
                1,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(3, 5, 7)
        );

        assertEquals(3, algorithm.getPendingStopsCount(0));

        algorithm.updateElevatorState(
                0,
                3,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.STOPPED,
                List.of(5, 7)
        );

        assertEquals(2, algorithm.getPendingStopsCount(0));
        assertEquals(3, algorithm.getCurrentFloor(0));
    }

    // 8. Έλεγχος επιλογής ανελκυστήρα
    @Test
    void selectsElevatorWithLowerEstimatedArrivalTime() {

        algorithm.updateElevatorState(
                0,
                4,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        algorithm.updateElevatorState(
                1,
                2,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        List<ElevatorAlgorithm.Assignment> assignments =
                algorithm.requestElevator(1, 3, 101);

        assertEquals(1, assignments.size());
        assertEquals(1, assignments.get(0).getElevator());

        assertEquals(1.9, assignments.get(0).getArrivalTime(), 0.001);
    }

    // 9. Έλεγχος επιτυχημένης ανάθεσης
    @Test
    void requestElevatorReservesCapacity() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        List<ElevatorAlgorithm.Assignment> assignments =
                algorithm.requestElevator(0, 2, 102);

        assertEquals(1, assignments.size());

        assertEquals(1, ElevatorAvailability.getPeople(0));
        assertEquals(1, algorithm.getPendingStopsCount(0));
    }

    // 10. Αποτυχημένη ανάθεση με επαναφορά στην ουρά
    @Test
    void failedAssignmentCanRequeueAsWaiting() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        List<ElevatorAlgorithm.Assignment> assignments =
                algorithm.requestElevator(0, 2, 103);

        assertEquals(1, assignments.size());
        assertEquals(1, ElevatorAvailability.getPeople(0));

        ElevatorAlgorithm.Assignment.RequestStatus result =
                algorithm.handleFailedAssignment(
                        assignments.get(0).getElevator(),
                        assignments.get(0).getStartfloor(),
                        assignments.get(0).getDestfloor(),
                        assignments.get(0).getRequestId(),
                        true
                );

        assertEquals(
                ElevatorAlgorithm.Assignment.RequestStatus.WAITING,
                result
        );

        assertEquals(1, WaitingQueue.getQueueSize());
        assertEquals(0, ElevatorAvailability.getPeople(0));
        assertEquals(0, algorithm.getPendingStopsCount(0));
    }

    // 11. Αποτυχημένη ανάθεση χωρίς επαναφορά
    @Test
    void failedAssignmentReturnsFailedWhenNotRequeued() {

        algorithm.updateElevatorState(
                0,
                0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
        );

        List<ElevatorAlgorithm.Assignment> assignments =
                algorithm.requestElevator(0, 2, 104);

        ElevatorAlgorithm.Assignment.RequestStatus result =
                algorithm.handleFailedAssignment(
                        0,
                        0,
                        2,
                        104,
                        false
                );

        assertEquals(
                ElevatorAlgorithm.Assignment.RequestStatus.FAILED,
                result
        );

        assertEquals(0, WaitingQueue.getQueueSize());
        assertEquals(0, ElevatorAvailability.getPeople(0));
    }

    // 12. Έλεγχος FIFO ουράς
    @Test
    void waitingQueuePreservesFifoOrder() {

        WaitingQueue.addRequest(1, 3, 201);
        WaitingQueue.addRequest(2, 4, 202);

        assertEquals(2, WaitingQueue.getQueueSize());

        // Πρώτο πρέπει να παραμείνει το αίτημα 201
        assertEquals(201, WaitingQueue.firstRequest().getRequestId());

        WaitingQueue.removeRequest();

        // Μετά την αφαίρεση του πρώτου, ακολουθεί το 202
        assertEquals(202, WaitingQueue.firstRequest().getRequestId());
    }

    // 13. Έλεγχος εγκυρότητας ορόφου
    @Test
    void rejectsInvalidFloor() {

        assertThrows(
                IllegalArgumentException.class,
                () -> algorithm.requestElevator(-1, 2, 105)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> algorithm.requestElevator(0, 10, 106)
        );
    }

    // 14. Έλεγχος εγκυρότητας ανελκυστήρα
    @Test
    void rejectsInvalidElevator() {

        assertThrows(
                IllegalArgumentException.class,
                () -> algorithm.calculateArrivalTime(2, 1)
        );
    }

    // 15. Έλεγχος αιτήματος στον ίδιο όροφο
    @Test
    void rejectsRequestOnSameFloor() {

        assertThrows(
                IllegalArgumentException.class,
                () -> algorithm.requestElevator(2, 2, 107)
        );
    }

    // 16. Έλεγχος null κατάστασης
    @Test
    void rejectsNullDirectionAndStatus() {

        assertThrows(
                IllegalArgumentException.class,
                () -> algorithm.updateElevatorState(
                        0,
                        1,
                        null,
                        ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> algorithm.updateElevatorState(
                        0,
                        1,
                        ElevatorAlgorithm.Elevator.Direction.IDLE,
                        null
                )
        );
    }

}
