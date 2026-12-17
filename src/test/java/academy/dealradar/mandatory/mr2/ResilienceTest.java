package academy.dealradar.mandatory.mr2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import academy.dealradar.config.AppConfig;
import academy.dealradar.mock.MockPartnerServer;
import academy.dealradar.service.ProviderPollingService;
import academy.dealradar.service.ProviderQueryResult;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MR2. Устойчивость")
class ResilienceTest {

    private static final String PRODUCT = "headphones-x";

    private AppConfig.ProviderConfig provider(String id, String url) {
        return new AppConfig.ProviderConfig(id, url);
    }

    private ProviderQueryResult fetch(List<AppConfig.ProviderConfig> providers, int timeoutMs, int retryCount) {

        return new ProviderPollingService().fetchAll(PRODUCT, providers, timeoutMs, retryCount);
    }

    @Test
    @DisplayName("Долгий ответ обрывается по timeout, остальные провайдеры обработаны")
    void slowProviderIsTimedOut() throws IOException {
        HttpServer server = MockPartnerServer.start(0);

        try {
            String base = "http://localhost:" + server.getAddress().getPort();

            ProviderQueryResult result = fetch(
                    List.of(
                            provider("provider-a", base + "/provider-a/offers?mode=slow"),
                            provider("provider-b", base + "/provider-b/offers")),
                    500,
                    0);

            assertEquals(1, result.offers().size());
            assertEquals(1, result.providerErrors().size());
            assertEquals("provider-b", result.offers().get(0).providerId());
            assertEquals("provider-a", result.providerErrors().get(0).providerId());

        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Retry: первый ответ 500, второй 200 — оффер попадает в результат")
    void retryRecoversFromServerError() throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);

        AtomicInteger requests = new AtomicInteger();

        server.createContext("/provider-a/offers", exchange -> {
            int attempt = requests.incrementAndGet();

            if (attempt == 1) {
                respond(exchange, 500, "{\"error\":\"temporary\"}");
            } else {
                respond(exchange, 200, """
                    {
                      "title": "Наушники X",
                      "price": 749000,
                      "currency": "RUB",
                      "deliveryDays": 2,
                      "inStock": true,
                      "link": "https://partner-a.example/headphones-x"
                    }
                    """);
            }
        });

        server.start();

        try {
            String url = "http://localhost:" + server.getAddress().getPort() + "/provider-a/offers";

            ProviderQueryResult result = fetch(List.of(provider("provider-a", url)), 2000, 1);

            assertEquals(2, requests.get());
            assertEquals(1, result.offers().size());
            assertTrue(result.providerErrors().isEmpty());
            assertEquals("provider-a", result.offers().get(0).providerId());

        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Ошибка 429 не теряется и попадает в отчёт")
    void tooManyRequestsIsReported() throws IOException {
        HttpServer server = MockPartnerServer.start(0);

        try {
            String url = "http://localhost:" + server.getAddress().getPort() + "/provider-a/offers?mode=429";

            ProviderQueryResult result = fetch(List.of(provider("provider-a", url)), 2000, 2);

            assertTrue(result.offers().isEmpty());
            assertEquals(1, result.providerErrors().size());
            assertEquals("provider-a", result.providerErrors().get(0).providerId());
            assertTrue(result.providerErrors().get(0).message().contains("429"));

        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Деградация: A и C работают, B отвечает 500 — запуск успешен")
    void partialDegradationStillSucceeds() throws IOException {
        HttpServer server = MockPartnerServer.start(0);

        try {
            String base = "http://localhost:" + server.getAddress().getPort();

            ProviderQueryResult result = fetch(
                    List.of(
                            provider("provider-a", base + "/provider-a/offers"),
                            provider("provider-b", base + "/provider-b/offers?mode=500"),
                            provider("provider-c", base + "/provider-c/offers")),
                    2000,
                    0);

            assertEquals(2, result.offers().size());
            assertEquals(1, result.providerErrors().size());

            assertTrue(result.offers().stream().anyMatch(o -> o.providerId().equals("provider-a")));

            assertTrue(result.offers().stream().anyMatch(o -> o.providerId().equals("provider-c")));

            assertEquals("provider-b", result.providerErrors().get(0).providerId());

        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Провайдеры опрашиваются параллельно, а не по очереди")
    void providersAreQueriedInParallel() throws IOException {
        HttpServer server = MockPartnerServer.start(0);

        try {
            String base = "http://localhost:" + server.getAddress().getPort();

            long start = System.nanoTime();

            ProviderQueryResult result = fetch(
                    List.of(
                            provider("provider-a", base + "/provider-a/offers?mode=slow"),
                            provider("provider-b", base + "/provider-b/offers?mode=slow"),
                            provider("provider-c", base + "/provider-c/offers?mode=slow")),
                    7000,
                    0);

            long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

            assertEquals(3, result.offers().size());
            assertTrue(result.providerErrors().isEmpty());

            assertTrue(elapsedMillis < 9000, "Провайдеры опрашивались слишком долго: " + elapsedMillis + " мс");

        } finally {
            server.stop(0);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws IOException {

        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");

        exchange.sendResponseHeaders(status, bytes.length);

        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
