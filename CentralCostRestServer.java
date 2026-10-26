import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;

public class CentralCostRestServer {
    public static void main (String[] args) throws IOException {
        //to port toy server mas 
        int port = 8080;
        //o http server 
        HttpServer server = HttpServer.create(new InetSocketAddress(port),0);
        //orizoume to endpoiont url path
        //oti aitima erxetai edw tha to diaxeirizetai i klasi RequestHandler
        server.createContext("/api/requests", new RequestHandler());
        server.setExecutor(null);
        server.start(); //jekinaei na trexei o server

        System.out.println("Το κεντρικό σύστημα (REST Server) ξεκίνησε επιτυχώς στην πόρτα "+port);
    }
    //klasi handler pou epejergazetai ta http aitimata
    static class RequestHandler implements HttpHandler {
        //sindeomaste me ton algorithmo
        private final ElevatorAlgorithm algorithm = new ElevatorAlgorithm();
        
        public void handle(HttpExchange exchange) throws IOException {
            //eleghoume an to aitija einai methodou POST 
            if ("POST".equals(exchange.getRequestMethod())){
                // diavazo to json apo to body tou request
                // paradeigma
                int startFloor = 1;
                int destinationFloor = 3;

                // prosthiki stin oura 
                boolean added = WaitingQueue.addRequest(startFloor, destinationFloor);
                if (!added) {
                    // an i oura einai gemati
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }

                // eleghos diathesimotitas
                boolean elevator0Free = ElevatorAvailability.getAvailability(0);
                boolean elevator1Free = ElevatorAvailability.getAvailability(1);

                // klisi algorithmoy
                // paradeigma a
                String assignedElevator = "A"; 

                // rest stelnei apantisi se json
                String response = "{\"assignedElevator\": \"" + assignedElevator + "\"}";
                
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.getBytes().length);
                
                OutputStream os = exchange.getResponseBody();
                os.write(response.getBytes());
                os.close();

            }else{
                exchange.sendResponseHeaders(405, -1);
            }
        }
        
    }
}
