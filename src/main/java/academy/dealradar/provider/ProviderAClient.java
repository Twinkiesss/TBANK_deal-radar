package academy.dealradar.provider;

import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public final class ProviderAClient {

    private static final String PROVIDER_ID = "provider-a";
    private static final int HTTP_SUCCESS_MIN = 200;
    private static final int HTTP_SUCCESS_MAX = 300;
    public static final int MIN_TIMEOUT_MS = 500;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final URI endpoint;
    private final HttpClient httpClient;
    private final Duration timeout;

    public ProviderAClient(String endpointUrl, int timeoutMs) {
        if (endpointUrl == null || endpointUrl.isBlank()) {
            throw new IllegalArgumentException("URL провайдера не задан");
        }
        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("Таймаут должен быть больше нуля");
        }

        endpoint = URI.create(endpointUrl);
        timeout = Duration.ofMillis(timeoutMs);
        httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public Offer fetch(String productId) throws IOException, InterruptedException {
        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException("Не задан productId");
        }

        String encodedProductId = URLEncoder.encode(productId, StandardCharsets.UTF_8);
        String separator = endpoint.getQuery() == null ? "?" : "&";
        URI requestUri = URI.create(endpoint + separator + "product=" + encodedProductId);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(requestUri)
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() < HTTP_SUCCESS_MIN || response.statusCode() >= HTTP_SUCCESS_MAX) {
            throw new IOException("Provider A вернул HTTP " + response.statusCode());
        }

        return parseResponse(productId, response.body());
    }

    private Offer parseResponse(String productId, String json) throws IOException {
        JsonNode root;

        try {
            root = OBJECT_MAPPER.readTree(json);
        } catch (IOException exception) {
            throw new IOException("Provider A вернул некорректный JSON", exception);
        }

        if (root == null || !root.isObject()) {
            throw new IOException("Некорректный формат ответа Provider A");
        }

        String title = requiredText(root, "title");
        long amountMinor = requiredLong(root, "price");
        String currency = requiredText(root, "currency");
        int deliveryDays = requiredInt(root, "deliveryDays");
        boolean available = requiredBoolean(root, "inStock");
        String link = requiredText(root, "link");

        URI url;

        try {
            url = URI.create(link);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Некорректная ссылка в ответе Provider A", exception);
        }

        try {
            Money money = new Money(amountMinor, currency);

            return new Offer(productId, PROVIDER_ID, title, money, url, available, deliveryDays);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Некорректные данные оффера Provider A", exception);
        }
    }

    private static String requiredText(JsonNode root, String field) throws IOException {
        JsonNode value = root.get(field);

        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IOException("Отсутствует обязательное текстовое поле: " + field);
        }

        return value.asText();
    }

    private static long requiredLong(JsonNode root, String field) throws IOException {
        JsonNode value = root.get(field);

        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IOException("Некорректное числовое поле: " + field);
        }

        return value.longValue();
    }

    private static int requiredInt(JsonNode root, String field) throws IOException {
        JsonNode value = root.get(field);

        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new IOException("Некорректное целочисленное поле: " + field);
        }

        return value.intValue();
    }

    private static boolean requiredBoolean(JsonNode root, String field) throws IOException {
        JsonNode value = root.get(field);

        if (value == null || !value.isBoolean()) {
            throw new IOException("Некорректное логическое поле: " + field);
        }

        return value.booleanValue();
    }
}
