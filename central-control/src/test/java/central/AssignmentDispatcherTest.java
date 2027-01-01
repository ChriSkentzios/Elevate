package central;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class AssignmentDispatcherTest {

    private static final Dispatcher.Assignment TO_A = new Dispatcher.Assignment("A", 1, 0, 2);
    private static final Dispatcher.Assignment TO_C = new Dispatcher.Assignment("C", 7, 5, 1);

    // Απαντά με τη σειρά τους κωδικούς που του δόθηκαν· -1 σημαίνει «καμία
    // απάντηση» (IOException). Κρατά κάθε κλήση.
    private static final class FakeTransport implements AssignmentTransport {
        final Deque<Integer> answers = new ArrayDeque<>();
        final List<String> urls = new ArrayList<>();
        final List<String> bodies = new ArrayList<>();

        FakeTransport(Integer... answers) {
            this.answers.addAll(List.of(answers));
        }

        @Override
        public int post(String url, String json) throws IOException {
            urls.add(url);
            bodies.add(json);
            int answer = answers.isEmpty() ? 202 : answers.poll();
            if (answer < 0) {
                throw new ConnectException("Connection refused");
            }
            return answer;
        }
    }

    private final List<Long> sleeps = new ArrayList<>();

    private AssignmentDispatcher dispatcher(AssignmentTransport transport) {
        return new AssignmentDispatcher("localhost", 8081, 3, transport, sleeps::add);
    }

    @Test
    void shouldPostTheContractJsonToTheElevatorPort() throws InterruptedException {

        FakeTransport transport = new FakeTransport(202);

        assertTrue(dispatcher(transport).deliver(TO_C));

        assertEquals(List.of("http://localhost:8083/assignments"), transport.urls);
        assertEquals(List.of("{\"elevator\": \"C\", \"requestId\": \"7\","
                + " \"originFloor\": 5, \"destinationFloor\": 1}"), transport.bodies);
        assertEquals(List.of(), sleeps);
    }

    @Test
    void shouldRetryWhenThereIsNoAnswerOrServerError() throws InterruptedException {

        FakeTransport transport = new FakeTransport(-1, 503, 202);

        assertTrue(dispatcher(transport).deliver(TO_A));

        assertEquals(3, transport.urls.size());
        assertEquals(List.of(500L, 1000L), sleeps);
    }

    @Test
    void shouldGiveUpAfterFourAttempts() throws InterruptedException {

        FakeTransport transport = new FakeTransport(-1, -1, -1, -1, 202);

        assertFalse(dispatcher(transport).deliver(TO_A));

        assertEquals(4, transport.urls.size());
        assertEquals(List.of(500L, 1000L, 2000L), sleeps);
    }

    @Test
    void shouldNotRetryWhenTheElevatorRejectsTheAssignment() throws InterruptedException {

        FakeTransport transport = new FakeTransport(400, 202);

        assertFalse(dispatcher(transport).deliver(TO_A));

        assertEquals(1, transport.urls.size());
        assertEquals(List.of(), sleeps);
    }

    @Test
    void shouldUseTheGivenHostAndFirstPort() {

        AssignmentDispatcher dispatcher =
                new AssignmentDispatcher("10.0.0.5", 9001, 3, new FakeTransport(), sleeps::add);

        assertEquals("http://10.0.0.5:9001/assignments", dispatcher.urlFor("A"));
        assertEquals("http://10.0.0.5:9003/assignments", dispatcher.urlFor("C"));
    }

    @Test
    void shouldRejectUnknownElevator() {

        AssignmentDispatcher dispatcher = dispatcher(new FakeTransport());

        assertThrows(IllegalArgumentException.class,
                () -> dispatcher.dispatch(new Dispatcher.Assignment("D", 1, 0, 2)));
    }

    @Test
    void shouldResetEveryElevatorOnce() {

        FakeTransport transport = new FakeTransport(200, 200, 200);

        assertEquals(List.of(), dispatcher(transport).resetElevators());

        assertEquals(List.of("http://localhost:8081/reset", "http://localhost:8082/reset",
                "http://localhost:8083/reset"), transport.urls);
        assertEquals(List.of("{}", "{}", "{}"), transport.bodies);
        assertEquals(List.of(), sleeps);
    }

    @Test
    void shouldReportElevatorsThatWereNotReset() {

        // Ο A δεν απαντά ούτε στη δεύτερη προσπάθεια, ο B απαντά 404
        // (π.χ. παλιά έκδοση, χωρίς δεύτερη προσπάθεια), ο C δέχεται.
        FakeTransport transport = new FakeTransport(-1, -1, 404, 200);

        assertEquals(List.of("A", "B"), dispatcher(transport).resetElevators());
        assertEquals(4, transport.urls.size());
    }

    @Test
    void shouldResetAnElevatorWhenTheSecondAttemptSucceeds() {

        // Η σύνδεση με τον A κόβεται στην πρώτη προσπάθεια· η δεύτερη πετυχαίνει.
        FakeTransport transport = new FakeTransport(-1, 200, 200, 200);

        assertEquals(List.of(), dispatcher(transport).resetElevators());

        assertEquals(List.of("http://localhost:8081/reset", "http://localhost:8081/reset",
                "http://localhost:8082/reset", "http://localhost:8083/reset"), transport.urls);
        // Η δεύτερη προσπάθεια γίνεται αμέσως.
        assertEquals(List.of(), sleeps);
    }

    @Test
    void shouldReportAnElevatorWhenBothAttemptsFail() {

        // Ο A δεν απαντά ούτε στη δεύτερη προσπάθεια· δεν γίνεται τρίτη.
        FakeTransport transport = new FakeTransport(-1, -1, 200, 200);

        assertEquals(List.of("A"), dispatcher(transport).resetElevators());

        assertEquals(List.of("http://localhost:8081/reset", "http://localhost:8081/reset",
                "http://localhost:8082/reset", "http://localhost:8083/reset"), transport.urls);
        assertEquals(List.of(), sleeps);
    }

    @Test
    void shouldNotRetryAResetThatGotAnAnswer() {

        // Ο A απαντά 500· η απάντηση ήρθε, άρα δεν ξαναδοκιμάζεται.
        FakeTransport transport = new FakeTransport(500, 200, 200);

        assertEquals(List.of("A"), dispatcher(transport).resetElevators());
        assertEquals(3, transport.urls.size());
    }

    @Test
    void shouldDropPendingAssignmentsOnClear() {

        // Χωρίς start(), οι αναθέσεις μένουν στις ουρές.
        AssignmentDispatcher dispatcher = dispatcher(new FakeTransport());
        dispatcher.dispatch(TO_A);
        dispatcher.dispatch(TO_C);
        assertEquals(2, dispatcher.pending());

        dispatcher.clear();

        assertEquals(0, dispatcher.pending());
    }

    @Test
    void shouldSendInOrderAndReportFailuresFromTheWorkers() throws InterruptedException {

        // Ο A δεν απαντά ποτέ· ο C δέχεται. Οι αναμονές δεν είναι πραγματικές.
        List<String> delivered = new CopyOnWriteArrayList<>();
        CountDownLatch done = new CountDownLatch(4);
        AssignmentTransport transport = (url, json) -> {
            if (url.endsWith(":8081/assignments")) {
                throw new ConnectException("Connection refused");
            }
            delivered.add(json);
            done.countDown();
            return 202;
        };
        List<Dispatcher.Assignment> failed = new CopyOnWriteArrayList<>();
        AssignmentDispatcher dispatcher =
                new AssignmentDispatcher("localhost", 8081, 3, transport, ms -> { });
        dispatcher.start(assignment -> {
            failed.add(assignment);
            done.countDown();
        });

        dispatcher.dispatch(TO_A);
        dispatcher.dispatch(new Dispatcher.Assignment("C", 1, 0, 2));
        dispatcher.dispatch(new Dispatcher.Assignment("C", 2, 0, 2));
        dispatcher.dispatch(new Dispatcher.Assignment("C", 3, 0, 2));

        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals(List.of(TO_A), failed);
        assertEquals(3, delivered.size());
        for (int i = 0; i < 3; i++) {
            assertTrue(delivered.get(i).contains("\"requestId\": \"" + (i + 1) + "\""));
        }
    }
}
