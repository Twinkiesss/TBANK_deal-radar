package academy.dealradar.provider;

import academy.dealradar.config.AppConfig;
import academy.dealradar.model.Offer;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

public final class ProviderClient {

    private static final int HTTP_SUCCESS_MIN = 200;
    private static final int HTTP_SUCCESS_MAX = 300;

    private final AppConfig.ProviderConfig provider;
    private final int retryCount;
    private final Duration timeout;
    private final HttpClient httpClient;
    private final ProviderAdapter adapter;
    private final ProviderResilienceSupport resilience;

    public ProviderClient(AppConfig.ProviderConfig provider, int timeoutMs, int retryCount) {
        this(provider, timeoutMs, retryCount, ProviderResilienceSupport.disabled());
    }

    public ProviderClient(
            AppConfig.ProviderConfig provider, int timeoutMs, int retryCount, ProviderResilienceSupport resilience) {

        if (provider == null) {
            throw new IllegalArgumentException("Провайдер не задан");
        }

        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("Timeout должен быть больше нуля");
        }

        if (retryCount < 0) {
            throw new IllegalArgumentException("Retry count не может быть отрицательным");
        }

        this.provider = provider;
        this.retryCount = retryCount;
        this.timeout = Duration.ofMillis(timeoutMs);
        this.adapter = ProviderAdapters.forProvider(provider.id());
        this.resilience = resilience == null ? ProviderResilienceSupport.disabled() : resilience;

        this.httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public Offer fetch(String productId) throws IOException, InterruptedException {
        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException("Не задан productId");
        }

        Optional<Offer> cached = resilience.getCached(provider.id(), productId);
        if (cached.isPresent()) {
            return cached.get();
        }

        String encodedProduct = URLEncoder.encode(productId, StandardCharsets.UTF_8);
        String separator = provider.url().contains("?") ? "&" : "?";
        URI uri = URI.create(provider.url() + separator + "product=" + encodedProduct);

        IOException lastException = null;

        for (int attempt = 0; attempt <= retryCount; attempt++) {
            try {
                Offer offer = executeSingleAttempt(productId, uri);
                resilience.putCached(provider.id(), productId, offer);
                return offer;
            } catch (ProviderHttpException exception) {
                lastException = exception;
                if (!exception.isRetryable() || attempt == retryCount) {
                    throw exception;
                }
            }
        }

        throw lastException == null ? new IOException("Не удалось получить предложение") : lastException;
    }

    private Offer executeSingleAttempt(String productId, URI uri) throws IOException, InterruptedException {
        resilience.acquirePermit(provider.id());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(timeout)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

        int status = response.statusCode();
        if (status < HTTP_SUCCESS_MIN || status >= HTTP_SUCCESS_MAX) {
            throw new ProviderHttpException(status);
        }

        return adapter.adapt(productId, provider.id(), response.body());
    }
}
