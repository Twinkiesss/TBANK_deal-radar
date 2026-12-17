package academy.dealradar.mandatory.mr3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import academy.dealradar.mock.MockPartnerServer;
import academy.dealradar.service.PriceHistoryStore;
import academy.dealradar.support.CliRunner;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("MR3. Алерты, история, отчёты")
class AlertsAndReportTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static com.sun.net.httpserver.HttpServer server;
    private static String baseUrl;

    @TempDir
    Path tempDir;

    @BeforeAll
    static void startServer() throws IOException {
        server = MockPartnerServer.start(0);
        baseUrl = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @Test
    @DisplayName("Цена не выше целевой поднимает алерт target_price_reached")
    void targetPriceAlertIsRaised() throws IOException {
        createConfig("headphones-x", 800000);

        CliRunner.Result result = run("--product", "headphones-x");

        assertEquals(0, result.exitCode(), result.toString());

        JsonNode report = readReport();

        assertTrue(report.toString().contains("target_price_reached"));
    }

    @Test
    @DisplayName("Цена ниже предыдущей поднимает алерт price_drop")
    void priceDropAlertIsRaised() throws IOException {
        createConfig("headphones-x", 2000000);
        createPreviousHistory(900000);

        CliRunner.Result result = run("--product", "headphones-x");

        assertEquals(0, result.exitCode(), result.toString());

        JsonNode report = readReport();

        assertTrue(report.toString().contains("price_drop"));
    }

    @Test
    @DisplayName("История цен создаётся, дополняется и отдаёт предыдущую лучшую цену")
    void priceHistoryIsPersisted() throws IOException {
        createConfig("headphones-x", 2000000);

        run("--product", "headphones-x");
        run("--product", "headphones-x");

        Path historyPath = tempDir.resolve(".deal-radar-history.json");

        assertTrue(Files.exists(historyPath));

        JsonNode history = MAPPER.readTree(historyPath.toFile());

        assertEquals(2, history.get("headphones-x").size());

        PriceHistoryStore store = new PriceHistoryStore(historyPath);

        assertEquals(739000L, store.previousBestPrice("headphones-x").orElseThrow());
    }

    @Test
    @DisplayName("JSON-отчёт содержит все обязательные поля")
    void jsonReportIsComplete() throws IOException {
        createConfig("headphones-x", 800000);

        CliRunner.Result result = run("--product", "headphones-x");

        assertEquals(0, result.exitCode(), result.toString());

        JsonNode report = readReport();

        assertTrue(report.has("generatedAt"));
        assertTrue(report.has("products"));
        assertTrue(report.has("status"));

        JsonNode product = report.get("products").get(0);

        assertTrue(product.has("productId"));
        assertTrue(product.has("offers"));
        assertTrue(product.has("bestOffer"));
        assertTrue(product.has("alerts"));
        assertTrue(product.has("providerErrors"));
    }

    @Test
    @DisplayName("Алерт с --notify-file: файл создан или дополнен, в нём товар, цена и провайдер")
    void notificationFileIsWritten() throws IOException {
        createConfig("headphones-x", 800000);

        CliRunner.Result result = run(
                "--product", "headphones-x",
                "--notify-file", "alerts.log");

        assertEquals(0, result.exitCode(), result.toString());

        Path notificationPath = tempDir.resolve("alerts.log");

        assertTrue(Files.exists(notificationPath));

        String content = Files.readString(notificationPath);

        assertTrue(content.contains("headphones-x"));
        assertTrue(content.contains("7390.00"));
        assertTrue(content.contains("provider-"));
    }

    @Test
    @DisplayName("Коды возврата: 0 при частичной деградации, 2 при некорректном вызове")
    void exitCodesFollowTheContract() throws IOException {
        createConfigWithProviderBFailure();

        CliRunner.Result partial = run("--product", "headphones-x");

        assertEquals(0, partial.exitCode(), partial.toString());

        JsonNode report = readReport();

        assertEquals("SUCCESS", report.get("status").asText());

        JsonNode product = report.get("products").get(0);

        assertEquals(1, product.get("providerErrors").size());

        CliRunner.Result invalid = run();

        assertEquals(2, invalid.exitCode(), invalid.toString());
    }

    private void createConfig(String productId, long targetPrice) throws IOException {

        writeConfig(productId, targetPrice, false);
    }

    private void createConfigWithProviderBFailure() throws IOException {
        writeConfig("headphones-x", 800000, true);
    }

    private void writeConfig(String productId, long targetPrice, boolean providerBFailure) throws IOException {

        String providerB = baseUrl + "/provider-b/offers";

        if (providerBFailure) {
            providerB += "?mode=500";
        }

        String json = """
                {
                  "timeoutMs": 2000,
                  "retryCount": 0,
                  "currency": "RUB",
                  "providers": [
                    {
                      "id": "provider-a",
                      "url": "%s/provider-a/offers"
                    },
                    {
                      "id": "provider-b",
                      "url": "%s"
                    },
                    {
                      "id": "provider-c",
                      "url": "%s/provider-c/offers"
                    }
                  ],
                  "products": [
                    {
                      "id": "%s",
                      "targetPriceMinor": %d
                    }
                  ]
                }
                """.formatted(baseUrl, providerB, baseUrl, productId, targetPrice);

        Files.writeString(tempDir.resolve("config.json"), json);
    }

    private void createPreviousHistory(long price) throws IOException {
        ObjectNode root = MAPPER.createObjectNode();
        ArrayNode entries = root.putArray("headphones-x");

        ObjectNode entry = entries.addObject();
        entry.put("timestamp", "2026-01-01T00:00:00Z");
        entry.put("priceMinor", price);
        entry.put("currency", "RUB");
        entry.put("providerId", "provider-a");

        MAPPER.writeValue(tempDir.resolve(".deal-radar-history.json").toFile(), root);
    }

    private CliRunner.Result run(String... args) {
        List<String> arguments = new java.util.ArrayList<>();

        arguments.add("--config");
        arguments.add("config.json");
        arguments.addAll(List.of(args));

        return CliRunner.run(tempDir, null, arguments.toArray(String[]::new));
    }

    private JsonNode readReport() throws IOException {
        return MAPPER.readTree(tempDir.resolve("report.json").toFile());
    }
}
