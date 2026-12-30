package central;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Ο χρόνος άφιξης με τις στάσεις που μένουν, σε κτίριο 10 ορόφων.
class ElevatorArrivalTimeTest {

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

    // Υπολογισμός χρόνου με βάση ορόφους και στάσεις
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

        // 4 όροφοι * 1.9 + 1 στάση * 3
        assertEquals(10.6, arrivalTime, 0.001);
    }

    // Υπολογισμός χρόνου σε κίνηση προς τα κάτω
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

        // 3 όροφοι * 1.9 + 1 στάση * 3
        assertEquals(8.7, arrivalTime, 0.001);
    }

    // Έλεγχος αλλαγής κατεύθυνσης και επιστροφής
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
        assertEquals(37.2, arrivalTime, 0.001);
    }

    // ΚΡΙΣΙΜΟ TEST ΕΡΓΑΣΙΑΣ 6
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
        assertEquals(37.2, elevatorA, 0.001);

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

    // Ο Α ανεβαίνει από τον 3ο στον 9ο και ο επιβάτης του 5ου κατεβαίνει:
    // ο Α τον παίρνει στον γυρισμό, οπότε πιο γρήγορος είναι ο ελεύθερος Β.
    @Test
    void countsTheTurnForPassengerInTheOppositeDirection() {

        algorithm.updateElevatorState(
                0,
                3,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(9)
        );

        algorithm.updateElevatorState(
                1,
                0,
                ElevatorAlgorithm.Elevator.Direction.IDLE,
                ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE,
                List.of()
        );

        // 6 όροφοι πάνω, μία στάση, 4 όροφοι κάτω.
        assertEquals(22.0, algorithm.calculateArrivalTime(0, 5, 0), 0.001);

        // Όποιος ανεβαίνει μπαίνει στον δρόμο.
        assertEquals(3.8, algorithm.calculateArrivalTime(0, 5, 8), 0.001);

        assertEquals(1, algorithm.requestElevator(5, 0, 101)
                .get(0).getElevator());
    }

    // Το ίδιο προς τα κάτω, και με δεύτερη στροφή για όποιον έμεινε πίσω.
    @Test
    void countsTheTurnsOfAnElevatorThatGoesDown() {

        algorithm.updateElevatorState(
                0,
                6,
                ElevatorAlgorithm.Elevator.Direction.DOWN,
                ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING,
                List.of(1, 8)
        );

        // Ανεβαίνει από τον 4ο: 5 όροφοι κάτω, μία στάση, 3 πάνω.
        assertEquals(18.2, algorithm.calculateArrivalTime(0, 4, 9), 0.001);

        // Κατεβαίνει από τον 7ο: 5 κάτω, 7 πάνω, 1 κάτω, δύο στάσεις.
        assertEquals(30.7, algorithm.calculateArrivalTime(0, 7, 0), 0.001);
    }

    // Έλεγχος καταχώρισης εκκρεμών στάσεων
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

    // Έλεγχος ενημέρωσης στάσεων από REST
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

    // Με ανοιχτές πόρτες μετρά ακόμα η διαδρομή που μένει.
    @Test
    void openDoorsDoNotHideTheRestOfTheRoute() {

        algorithm.updateElevatorState(
                0,
                4,
                ElevatorAlgorithm.Elevator.Direction.UP,
                ElevatorAlgorithm.Elevator.ElevatorStatus.STOPPED,
                List.of(9)
        );

        // 5 όροφοι πάνω, μία στάση, 8 όροφοι κάτω.
        assertEquals(27.7, algorithm.calculateArrivalTime(0, 1), 0.001);

        // Στον ίδιο όροφο ο επιβάτης μπαίνει αμέσως.
        assertEquals(0, algorithm.calculateArrivalTime(0, 4), 0.001);
    }
}
