package central;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StatusPollerTest {

    private static final String MOVING = "{\"elevator\":\"A\",\"state\":\"MOVING\",\"floor\":3,"
            + "\"direction\":\"UP\",\"doors\":\"CLOSED\",\"load\":2,\"capacity\":12,"
            + "\"onboard\":[\"1\",\"4\"],\"stops\":[{\"floor\":5,\"pickUp\":[],\"dropOff\":[\"1\"]},"
            + "{\"floor\":7,\"pickUp\":[\"6\"],\"dropOff\":[\"4\"]}],"
            + "\"timestamp\":\"2026-12-05T15:33:13.227Z\"}";

    @Test
    void shouldReadPositionAndStops() {
        StatusPoller.Status status = StatusPoller.parse(MOVING);

        assertEquals(3, status.floor());
        assertEquals(ElevatorAlgorithm.Elevator.Direction.UP, status.direction());
        assertEquals(ElevatorAlgorithm.Elevator.ElevatorStatus.MOVING, status.state());
        assertEquals(List.of(5, 7), status.stops());
    }

    @Test
    void shouldMapIdleAndDoorsOpen() {
        StatusPoller.Status idle = StatusPoller.parse(
                "{\"state\":\"IDLE\",\"floor\":0,\"direction\":\"NONE\",\"stops\":[]}");
        assertEquals(ElevatorAlgorithm.Elevator.Direction.IDLE, idle.direction());
        assertEquals(ElevatorAlgorithm.Elevator.ElevatorStatus.IDLE, idle.state());
        assertEquals(List.of(), idle.stops());

        StatusPoller.Status doorsOpen = StatusPoller.parse(
                "{\"state\":\"DOORS_OPEN\",\"floor\":2,\"direction\":\"DOWN\",\"stops\":[]}");
        assertEquals(ElevatorAlgorithm.Elevator.ElevatorStatus.STOPPED, doorsOpen.state());

        assertNull(StatusPoller.parse("{\"error\": \"Unknown elevator: Z\"}"));
    }

    @Test
    void shouldAskEveryElevatorAndSkipThoseThatDoNotAnswer() throws InterruptedException {
        List<String> urls = new ArrayList<>();
        List<Integer> answered = new ArrayList<>();
        List<Integer> silent = new ArrayList<>();

        StatusPoller poller = new StatusPoller("localhost", 8081, 2, url -> {
            urls.add(url);
            if (url.contains("8081")) {
                throw new IOException("Connection refused");
            }
            return MOVING;
        }, millis -> { }, (elevator, status) -> answered.add(elevator), silent::add);

        poller.pollOnce();

        assertEquals(List.of("http://localhost:8081/status", "http://localhost:8082/status"), urls);
        assertEquals(List.of(1), answered);
        assertEquals(List.of(0), silent);
    }
}
