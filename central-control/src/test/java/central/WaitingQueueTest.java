package central;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WaitingQueueTest {

    @BeforeEach
    void setUp() {
        // Καθαρισμός της ουράς πριν από κάθε test
        while (!WaitingQueue.EmptyQueue()) {
            WaitingQueue.removeRequest();
        }
    }

    @Test
    void shouldAddRequestSuccessfully() {

        WaitingQueue.Request request =
                WaitingQueue.addRequest(0, 2, 101);

        assertNotNull(request);
        assertEquals(101, request.getRequestId());
        assertEquals(0, request.getStartfloor());
        assertEquals(2, request.getDestfloor());
    }

    @Test
    void shouldReturnFirstRequest() {

        WaitingQueue.addRequest(0, 1, 101);
        WaitingQueue.addRequest(1, 2, 102);

        WaitingQueue.Request first = WaitingQueue.firstRequest();

        assertNotNull(first);
        assertEquals(101, first.getRequestId());
    }

    @Test
    void shouldRemoveFirstRequest() {

        WaitingQueue.addRequest(0, 1, 101);
        WaitingQueue.addRequest(1, 2, 102);

        WaitingQueue.removeRequest();

        assertEquals(102,
                WaitingQueue.firstRequest().getRequestId());
    }

    @Test
    void shouldReturnTrueWhenQueueIsEmpty() {

        assertTrue(WaitingQueue.EmptyQueue());
    }

    @Test
    void shouldReturnFalseWhenQueueHasRequests() {

        WaitingQueue.addRequest(0, 2, 101);

        assertFalse(WaitingQueue.EmptyQueue());
    }

    @Test
    void shouldReturnCorrectQueueSize() {

        WaitingQueue.addRequest(0, 1, 101);
        WaitingQueue.addRequest(1, 2, 102);
        WaitingQueue.addRequest(2, 0, 103);

        assertEquals(3, WaitingQueue.getQueueSize());
    }

    @Test
    void shouldReturnCorrectQueuePosition() {

        WaitingQueue.addRequest(0, 1, 101);
        WaitingQueue.addRequest(1, 2, 102);
        WaitingQueue.addRequest(2, 0, 103);

        assertEquals(1, WaitingQueue.getQueuePosition(101));
        assertEquals(2, WaitingQueue.getQueuePosition(102));
        assertEquals(3, WaitingQueue.getQueuePosition(103));
    }

    @Test
    void shouldReturnMinusOneForUnknownRequest() {

        WaitingQueue.addRequest(0, 1, 101);

        assertEquals(-1, WaitingQueue.getQueuePosition(999));
    }

    @Test
    void shouldFollowFIFOOrder() {

        WaitingQueue.addRequest(0, 1, 101);
        WaitingQueue.addRequest(1, 2, 102);
        WaitingQueue.addRequest(2, 0, 103);

        assertEquals(101,
                WaitingQueue.firstRequest().getRequestId());

        WaitingQueue.removeRequest();

        assertEquals(102,
                WaitingQueue.firstRequest().getRequestId());

        WaitingQueue.removeRequest();

        assertEquals(103,
                WaitingQueue.firstRequest().getRequestId());
    }

    @Test
    void shouldAcceptExactly50Requests() {

        for (int i = 1; i <= 50; i++) {
            assertNotNull(
                    WaitingQueue.addRequest(0, 1, i)
            );
        }

        assertEquals(50, WaitingQueue.getQueueSize());
    }

    @Test
    void shouldNotAcceptMoreThan50Requests() {

        for (int i = 1; i <= 50; i++) {
            WaitingQueue.addRequest(0, 1, i);
        }

        WaitingQueue.Request result =
                WaitingQueue.addRequest(1, 2, 51);

        assertNull(result);
        assertEquals(50, WaitingQueue.getQueueSize());
    }

    @Test
    void shouldReturnNullWhenQueueIsEmpty() {

        assertNull(WaitingQueue.firstRequest());
    }

    @Test
    void shouldNotThrowExceptionWhenRemovingFromEmptyQueue() {

        assertDoesNotThrow(WaitingQueue::removeRequest);

        assertTrue(WaitingQueue.EmptyQueue());
    }
}
