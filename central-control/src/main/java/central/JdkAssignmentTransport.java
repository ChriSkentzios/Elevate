package central;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

// Η πραγματική αποστολή, με τον HTTP client της Java. Χρονικά όρια όπως
// στη διεπαφή και στον ανελκυστήρα: 2 s για τη σύνδεση, 5 s για την απάντηση.
class JdkAssignmentTransport implements AssignmentTransport {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(5);
    static final Duration STATUS_TIMEOUT = Duration.ofSeconds(1);

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();

    @Override
    public int post(String url, String json) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(RESPONSE_TIMEOUT)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();

        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    // GET για το /status των ανελκυστήρων: το σώμα μιας απάντησης 200,
    // αλλιώς IOException. Μικρό χρονικό όριο, γιατί η ερώτηση επαναλαμβάνεται
    // κάθε δευτερόλεπτο.
    String get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(STATUS_TIMEOUT)
                .GET()
                .build();

        HttpResponse<String> response = client.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode());
        }
        return response.body();
    }
}
