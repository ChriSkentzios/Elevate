package central;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class CentralCostRestServer {
    public static void main(String[] args) throws IOException {
        int port = 8080;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/requests", new RequestsHandler());
        server.createContext("/config", new ConfigHandler());
        server.createContext("/elevators", new ElevatorsHandler());
        server.createContext("/reset", new ResetHandler());

        server.setExecutor(null);
        server.start();

        System.out.println("Το κεντρικό σύστημα (REST Server) ξεκίνησε επιτυχώς στην πόρτα " + port);
    }

    static class RequestRecord {
        final int requestId;
        final int startFloor;
        final int destinationFloor;
        String status;
        String elevator;

        RequestRecord(int requestId, int startFloor, int destinationFloor, String status, String elevator) {
            this.requestId = requestId;
            this.startFloor = startFloor;
            this.destinationFloor = destinationFloor;
            this.status = status;
            this.elevator = elevator;
        }

        String toJson() {
            String elevatorJson = (elevator == null) ? "null" : "\"" + elevator + "\"";
            // Το id στέλνεται ως κείμενο ("1"), όπως το χρησιμοποιούν όλα τα υποσυστήματα.
            return "{"
                    + "\"requestId\": \"" + requestId + "\", "
                    + "\"status\": \"" + status + "\", "
                    + "\"elevator\": " + elevatorJson
                    + "}";
        }
    }

    // POST /requests, GET /requests, GET /requests/{id}
    static class RequestsHandler implements HttpHandler {
        private final ElevatorAlgorithm algorithm = new ElevatorAlgorithm();
        private final AtomicInteger requestIdCounter = new AtomicInteger(1);
        private final Map<Integer, RequestRecord> requestsStore = new ConcurrentHashMap<>();

        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if ("POST".equals(method)) {
                String body = readBody(exchange);
                int startFloor = extractIntOrDefault(body, "startFloor", 1);
                int destinationFloor = extractIntOrDefault(body, "destinationFloor", 3);

                int requestId = requestIdCounter.getAndIncrement();
                boolean added = WaitingQueue.addRequest(startFloor, destinationFloor, requestId) != null;
                if (!added) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }

                boolean elevator0Free = ElevatorAvailability.getAvailability(0);
                boolean elevator1Free = ElevatorAvailability.getAvailability(1);

                // Παράδειγμα λογικής: αν υπάρχει διαθέσιμος ανελκυστήρας -> ASSIGNED, αλλιώς WAITING
                boolean hasFreeElevator = elevator0Free || elevator1Free;
                String status = hasFreeElevator ? "ASSIGNED" : "WAITING";
                String assignedElevator = hasFreeElevator ? "A" : null;

                RequestRecord record = new RequestRecord(requestId, startFloor, destinationFloor, status, assignedElevator);
                requestsStore.put(requestId, record);

                sendJsonResponse(exchange, 200, record.toJson());

            } else if ("GET".equals(method)) {
                if (path.matches("^/requests/\\d+$")) {
                    int id = Integer.parseInt(path.substring(path.lastIndexOf('/') + 1));
                    RequestRecord record = requestsStore.get(id);
                    if (record == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    sendJsonResponse(exchange, 200, record.toJson());
                } else {
                    StringBuilder sb = new StringBuilder("[");
                    boolean first = true;
                    for (RequestRecord r : requestsStore.values()) {
                        if (!first) sb.append(", ");
                        sb.append(r.toJson());
                        first = false;
                    }
                    sb.append("]");
                    sendJsonResponse(exchange, 200, sb.toString());
                }
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // GET /config
    static class ConfigHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equals(exchange.getRequestMethod())) {
                String response = "{\"minFloors\": 3, \"maxFloors\": 200, \"minElevators\": 2, \"maxElevators\": 20}";
                sendJsonResponse(exchange, 200, response);
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // GET /elevators & POST /elevators
    static class ElevatorsHandler implements HttpHandler {
        private volatile String lastElevatorsJson = "["
                + "{\"id\": \"A\", \"floor\": 1, \"free\": true}, "
                + "{\"id\": \"B\", \"floor\": 5, \"free\": false}"
                + "]";

        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            if ("GET".equals(method)) {
                sendJsonResponse(exchange, 200, lastElevatorsJson);
            } else if ("POST".equals(method)) {
                String body = readBody(exchange).trim();
                if (!body.isEmpty()) {
                    lastElevatorsJson = body;
                }
                sendJsonResponse(exchange, 200, "{\"status\": \"ELEVATORS_UPDATED\"}");
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // POST /reset
    static class ResetHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equals(exchange.getRequestMethod())) {
                sendJsonResponse(exchange, 200, "{\"status\": \"RESET_SUCCESS\"}");
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int extractIntOrDefault(String json, String key, int defaultValue) {
        if (json == null || json.isEmpty()) {
            return defaultValue;
        }
        String pattern = "\"" + key + "\"\\s*:\\s*(-?\\d+)";
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(pattern).matcher(json);
        if (matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return defaultValue;
    }

    private static void sendJsonResponse(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
