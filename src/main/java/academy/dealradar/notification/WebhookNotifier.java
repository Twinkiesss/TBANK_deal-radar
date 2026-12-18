package academy.dealradar.notification;

import static academy.dealradar.provider.ProviderAClient.MIN_TIMEOUT_MS;

import academy.dealradar.service.PriceAlert;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class WebhookNotifier {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int HTTP_SUCCESS_MIN = 200;
    private static final int HTTP_SUCCESS_MAX = 300;

    private WebhookNotifier() {}

    public static void send(URI webhookUri, List<PriceAlert> alerts, int timeoutMs)
            throws IOException, InterruptedException {
        if (webhookUri == null || alerts == null || alerts.isEmpty()) {
            return;
        }

        Duration timeout = Duration.ofMillis(Math.max(timeoutMs, MIN_TIMEOUT_MS));
        HttpClient client = HttpClient.newBuilder().connectTimeout(timeout).build();

        String payload = MAPPER.writeValueAsString(Map.of(
                "sentAt", Instant.now().toString(),
                "alertsCount", alerts.size(),
                "alerts", alerts));

        HttpRequest request = HttpRequest.newBuilder(webhookUri)
                .timeout(timeout)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response =
                client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() < HTTP_SUCCESS_MIN || response.statusCode() >= HTTP_SUCCESS_MAX) {
            throw new IOException("Webhook вернул HTTP " + response.statusCode());
        }
    }
}
