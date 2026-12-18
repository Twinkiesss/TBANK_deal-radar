package academy.dealradar.service;

import academy.dealradar.model.Money;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public final class CurrencyConverter {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int HTTP_OK = 200;
    private static final int MIN_TIMEOUT_MS = 500;

    private final @Nullable URI fxEndpoint;
    private final HttpClient httpClient;
    private final Duration timeout;
    private final Map<String, BigDecimal> rateCache = new ConcurrentHashMap<>();

    public CurrencyConverter(@Nullable String fxUrl, int timeoutMs) {
        this.fxEndpoint = (fxUrl == null || fxUrl.isBlank()) ? null : URI.create(fxUrl);
        this.timeout = Duration.ofMillis(Math.max(timeoutMs, MIN_TIMEOUT_MS));
        this.httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public Money convert(Money source, String targetCurrency) throws IOException, InterruptedException {
        String target = targetCurrency.trim().toUpperCase(Locale.ROOT);
        if (source.currency().equals(target)) {
            return source;
        }

        if (fxEndpoint == null) {
            throw new IOException("Не задан --fx-url для конвертации из " + source.currency() + " в " + target);
        }

        BigDecimal rate = fetchRate(source.currency(), target);
        long convertedMinor = BigDecimal.valueOf(source.amountMinor())
                .multiply(rate)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();

        return new Money(convertedMinor, target);
    }

    private BigDecimal fetchRate(String from, String to) throws IOException, InterruptedException {
        URI endpoint = fxEndpoint;
        if (endpoint == null) {
            throw new IOException("Не задан --fx-url для конвертации из " + from + " в " + to);
        }

        String key = from + "->" + to;
        BigDecimal cached = rateCache.get(key);
        if (cached != null) {
            return cached;
        }

        String separator = endpoint.toString().contains("?") ? "&" : "?";
        URI uri = URI.create(endpoint
                + separator
                + "from="
                + URLEncoder.encode(from, StandardCharsets.UTF_8)
                + "&to="
                + URLEncoder.encode(to, StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        if (response.statusCode() != HTTP_OK) {
            throw new IOException("FX API вернул HTTP " + response.statusCode());
        }

        JsonNode root = MAPPER.readTree(response.body());
        JsonNode rateNode = root.get("rate");
        if (rateNode == null || !rateNode.isNumber()) {
            throw new IOException("Некорректный ответ FX API: отсутствует поле rate");
        }

        BigDecimal rate = rateNode.decimalValue();
        if (rate.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IOException("Некорректный курс валюты: " + rate);
        }

        rateCache.put(key, rate);
        return rate;
    }
}
