package rest;

import control.ElevatorEvent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventSenderTest {

    private static final String CENTRAL = "http://localhost:8080";

    private static final ElevatorEvent PICKED_UP = new ElevatorEvent(
            "A", ElevatorEvent.Type.PICKED_UP, "1", 0, 1000L);
    private static final ElevatorEvent DROPPED_OFF = new ElevatorEvent(
            "A", ElevatorEvent.Type.DROPPED_OFF, "1", 2, 9000L);
    private static final ElevatorEvent IDLE = new ElevatorEvent(
            "A", ElevatorEvent.Type.IDLE, null, 2, 9001L);

    // Ψεύτικη αποστολή: απαντά με τη σειρά τους κωδικούς που της δόθηκαν·
    // το -1 σημαίνει «καμία απάντηση». Καταγράφει κάθε κλήση.
    private static final class ScriptedTransport implements EventTransport {
        final List<String> urls = new ArrayList<>();
        final List<String> bodies = new ArrayList<>();
        private final int[] answers;

        ScriptedTransport(int... answers) {
            this.answers = answers;
        }

        @Override
        public int post(String url, String json) throws IOException {
            urls.add(url);
            bodies.add(json);
            int answer = answers[Math.min(bodies.size(), answers.length) - 1];
            if (answer < 0) {
                throw new ConnectException("Connection refused");
            }
            return answer;
        }
    }

    private static final class RecordingSleeper implements Sleeper {
        final List<Long> pauses = new ArrayList<>();

        @Override
        public void sleep(long milliseconds) {
            pauses.add(milliseconds);
        }
    }

    @Test
    void testJsonFollowsTheContract() {
        assertEquals("{\"elevator\": \"A\", \"event\": \"PICKED_UP\", "
                        + "\"requestId\": \"1\", \"floor\": 0, "
                        + "\"timeMs\": 1000}",
                EventSender.toJson(PICKED_UP));
    }

    @Test
    void testIdleEventHasNullRequestId() {
        assertEquals("{\"elevator\": \"A\", \"event\": \"IDLE\", "
                        + "\"requestId\": null, \"floor\": 2, "
                        + "\"timeMs\": 9001}",
                EventSender.toJson(IDLE));
    }

    @Test
    void testQuotesInRequestIdAreEscaped() {
        ElevatorEvent event = new ElevatorEvent(
                "A", ElevatorEvent.Type.PICKED_UP, "a\"b", 0, 1L);

        assertTrue(EventSender.toJson(event)
                .contains("\"requestId\": \"a\\\"b\""));
    }

    @Test
    void testEventIsPostedToTheEventsPath() throws InterruptedException {
        ScriptedTransport transport = new ScriptedTransport(200);
        RecordingSleeper sleeper = new RecordingSleeper();
        EventSender sender = new EventSender(CENTRAL, transport, sleeper, 10);

        assertTrue(sender.deliver(PICKED_UP));

        assertEquals(List.of("http://localhost:8080/events"), transport.urls);
        assertEquals(List.of(EventSender.toJson(PICKED_UP)),
                transport.bodies);
        assertEquals(List.of(), sleeper.pauses);
    }

    @Test
    void testRetriesAfterNoAnswer() throws InterruptedException {
        ScriptedTransport transport = new ScriptedTransport(-1, -1, 200);
        RecordingSleeper sleeper = new RecordingSleeper();
        EventSender sender = new EventSender(CENTRAL, transport, sleeper, 10);

        assertTrue(sender.deliver(DROPPED_OFF));

        assertEquals(3, transport.bodies.size());
        assertEquals(List.of(500L, 1000L), sleeper.pauses);
    }

    @Test
    void testRetriesAfterServerError() throws InterruptedException {
        ScriptedTransport transport = new ScriptedTransport(503, 200);
        RecordingSleeper sleeper = new RecordingSleeper();
        EventSender sender = new EventSender(CENTRAL, transport, sleeper, 10);

        assertTrue(sender.deliver(DROPPED_OFF));

        assertEquals(2, transport.bodies.size());
        assertEquals(List.of(500L), sleeper.pauses);
    }

    @Test
    void testGivesUpAfterThreeRetries() throws InterruptedException {
        ScriptedTransport transport = new ScriptedTransport(-1);
        RecordingSleeper sleeper = new RecordingSleeper();
        EventSender sender = new EventSender(CENTRAL, transport, sleeper, 10);

        assertFalse(sender.deliver(DROPPED_OFF));

        assertEquals(4, transport.bodies.size());
        assertEquals(List.of(500L, 1000L, 2000L), sleeper.pauses);
    }

    @Test
    void testRefusedEventIsNotRetried() throws InterruptedException {
        ScriptedTransport transport = new ScriptedTransport(400);
        RecordingSleeper sleeper = new RecordingSleeper();
        EventSender sender = new EventSender(CENTRAL, transport, sleeper, 10);

        assertFalse(sender.deliver(PICKED_UP));

        assertEquals(1, transport.bodies.size());
        assertEquals(List.of(), sleeper.pauses);
    }

    @Test
    void testEventsAreSentInTheOrderTheyHappened()
            throws InterruptedException {

        List<String> sent = new CopyOnWriteArrayList<>();
        CountDownLatch allSent = new CountDownLatch(3);
        EventSender sender = new EventSender(CENTRAL, (url, json) -> {
            sent.add(json);
            allSent.countDown();
            return 200;
        }, milliseconds -> { }, 10);

        sender.onEvent(PICKED_UP);
        sender.onEvent(DROPPED_OFF);
        sender.onEvent(IDLE);
        sender.start();

        assertTrue(allSent.await(5, TimeUnit.SECONDS));
        assertEquals(List.of(EventSender.toJson(PICKED_UP),
                        EventSender.toJson(DROPPED_OFF),
                        EventSender.toJson(IDLE)),
                sent);
    }

    @Test
    void testElevatorDoesNotWaitWhenNobodyAnswers() {
        // Η αποστολή «κολλάει» μέχρι το τέλος του test.
        CountDownLatch release = new CountDownLatch(1);
        EventSender sender = new EventSender(CENTRAL, (url, json) -> {
            release.await();
            return 200;
        }, milliseconds -> { }, 10);
        sender.start();

        try {
            assertTimeoutPreemptively(Duration.ofSeconds(1), () -> {
                sender.onEvent(PICKED_UP);
                sender.onEvent(DROPPED_OFF);
                sender.onEvent(IDLE);
            });
        } finally {
            release.countDown();
        }
    }

    @Test
    void testClearDropsEventsNotYetSent() {
        EventSender sender = new EventSender(CENTRAL,
                new ScriptedTransport(200), new RecordingSleeper(), 10);

        sender.onEvent(PICKED_UP);
        sender.onEvent(DROPPED_OFF);
        sender.clear();
        sender.onEvent(IDLE);

        assertEquals(List.of(IDLE), sender.queuedEvents());
    }

    @Test
    void testFullQueueDropsTheOldestEvent() {
        EventSender sender = new EventSender(CENTRAL,
                new ScriptedTransport(200), new RecordingSleeper(), 2);

        sender.onEvent(PICKED_UP);
        sender.onEvent(DROPPED_OFF);
        sender.onEvent(IDLE);

        assertEquals(List.of(DROPPED_OFF, IDLE), sender.queuedEvents());
    }
}
