package evaluation.model;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EvaluatedRequestTest {

    @Test
    void testCompletedRequest() {
        // Κανονική ολοκληρωμένη διαδρομή (αναμονή 8s, διαδρομή 12s)
        EvaluatedRequest req = new EvaluatedRequest("req-1", 10.0, 12.0, 18.0, 30.0);

        assertEquals("req-1", req.getId());
        assertTrue(req.isCompleted());
        assertEquals(8.0, req.waitingTime());
        assertEquals(12.0, req.travelTime());
    }

    @Test
    void testIncompleteRequest() {
        // Αίτημα που δεν εξυπηρετήθηκε ποτέ
        EvaluatedRequest req = new EvaluatedRequest("req-2", 10.0, 12.0, null, null);

        assertFalse(req.isCompleted());
        assertNull(req.waitingTime());
        assertNull(req.travelTime());
    }

    @Test
    void testInTransitRequest() {
        // Επιβάτης που μπήκε στον ανελκυστήρα αλλά δεν έφτασε ακόμα στον προορισμό
        EvaluatedRequest req = new EvaluatedRequest("req-3", 10.0, 12.0, 15.0, null);

        assertFalse(req.isCompleted());
        assertEquals(5.0, req.waitingTime());
        assertNull(req.travelTime());
    }

    @Test
    void testInvalidInputs() {
        // Έλεγχος ότι πετάει exception σε κενό ID ή αρνητικό χρόνο
        assertThrows(IllegalArgumentException.class, () ->
                new EvaluatedRequest("", 10.0, null, null, null));

        assertThrows(IllegalArgumentException.class, () ->
                new EvaluatedRequest("req-4", -1.0, null, null, null));
    }
}