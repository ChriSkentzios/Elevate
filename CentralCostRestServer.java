import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

public class CentralCostRestServer {
    public static void main (String[] args) throws IOException {
        // Το port του server μας 
        int port = 8080;
        // Ο HTTP server 
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        
        // Ορισμός των endpoints σύμφωνα με την παρουσίαση (σελ. 7)
        server.createContext("/api/requests", new RequestsHandler());
        server.createContext("/api/config", new ConfigHandler());
        server.createContext("/api/elevators", new ElevatorsHandler());
        server.createContext("/api/reset", new ResetHandler());
        
        server.setExecutor(null);
        server.start(); // Ξεκινάει να τρέχει ο server

        System.out.println("Το κεντρικό σύστημα (REST Server) ξεκίνησε επιτυχώς στην πόρτα " + port);
    }

    // 1. Handler για τα αιτήματα: POST /api/requests, GET /api/requests, GET /api/requests/{id}
    static class RequestsHandler implements HttpHandler {
        private final ElevatorAlgorithm algorithm = new ElevatorAlgorithm();
        
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod();
            String path = exchange.getRequestURI().getPath();

            if ("POST".equals(method)) {
                // POST /api/requests -> Νέο αίτημα
                // (Εδώ διαβάζεις τα δεδομένα από το body, π.χ. startFloor, destinationFloor)
                int startFloor = 1;
                int destinationFloor = 3;

                boolean added = WaitingQueue.addRequest(startFloor, destinationFloor);
                if (!added) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }

                String assignedElevator = "A"; 
                String response = "{\"assignedElevator\": \"" + assignedElevator + "\"}";
                
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.getBytes().length);
                
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();

            } else if ("GET".equals(method)) {
                // Ελέγχουμε αν ζητείται συγκεκριμένο ID (π.χ. /api/requests/1) ή όλα (/api/requests)
                if (path.matches("^/api/requests/\\d+$")) {
                    // GET /api/requests/{id} -> Κατάσταση αιτήματος
                    String response = "{\"requestId\": 1, \"status\": \"PENDING\"}";
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, response.getBytes().length);
                    OutputStream os = exchange.getResponseBody();
                    os.write(response.getBytes());
                    os.close();
                } else {
                    // GET /api/requests -> Όλα τα αιτήματα
                    String response = "[{\"requestId\": 1, \"start\": 1, \"destination\": 3}]";
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, response.getBytes().length);
                    OutputStream os = exchange.getResponseBody();
                    os.write(response.getBytes());
                    os.close();
                }
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // 2. Handler για τις παραμέτρους λειτουργίας: GET /api/config
    static class ConfigHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equals(exchange.getRequestMethod())) {
                String response = "{\"minFloors\": 3, \"maxFloors\": 200, \"minElevators\": 2, \"maxElevators\": 20}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.getBytes().length);
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // 3. Handler για την κατάσταση των ανελκυστήρων: GET /api/elevators
    static class ElevatorsHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("GET".equals(exchange.getRequestMethod())) {
                String response = "[{\"id\": \"A\", \"floor\": 1, \"free\": true}, {\"id\": \"B\", \"floor\": 5, \"free\": false}]";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.getBytes().length);
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }

    // 4. Handler για την επαναφορά: POST /api/reset
    static class ResetHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            if ("POST".equals(exchange.getRequestMethod())) {
                // Ενέργεια επαναφοράς συστήματος
                String response = "{\"status\": \"RESET_SUCCESS\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.getBytes().length);
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }
    }
}
