package evaluation.model;

// Represents a passenger trip request in an evaluation scenario.
// Uses startFloor and destinationFloor to match the central-control API.
public class PassengerRequest {

    private final String requestId;
    private final long submitTimeMs;
    private final int startFloor;
    private final int destinationFloor;

    public PassengerRequest(String requestId, long submitTimeMs, int startFloor, int destinationFloor) {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("Request ID must not be empty");
        }
        if (submitTimeMs < 0) {
            throw new IllegalArgumentException("Submit time cannot be negative");
        }
        // Same validation rule as central-control: origin and destination must differ
        if (startFloor == destinationFloor) {
            throw new IllegalArgumentException("Start floor and destination floor must differ");
        }

        this.requestId = requestId;
        this.submitTimeMs = submitTimeMs;
        this.startFloor = startFloor;
        this.destinationFloor = destinationFloor;
    }

    public String getRequestId() {
        return requestId;
    }

    public long getSubmitTimeMs() {
        return submitTimeMs;
    }

    public int getStartFloor() {
        return startFloor;
    }

    public int getDestinationFloor() {
        return destinationFloor;
    }
}