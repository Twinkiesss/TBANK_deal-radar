package academy.dealradar.service;

import academy.dealradar.config.AppConfig;
import academy.dealradar.model.Offer;
import academy.dealradar.provider.ProviderClient;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ProviderPollingService {

    public ProviderQueryResult fetchAll(
            String productId, List<AppConfig.ProviderConfig> providers, int timeoutMs, int retryCount) {
        if (providers == null || providers.isEmpty()) {
            throw new IllegalArgumentException("Список провайдеров пуст");
        }

        ExecutorService executor = Executors.newFixedThreadPool(providers.size());

        try {
            List<CompletableFuture<ProviderOutcome>> futures = providers.stream()
                    .map(provider -> CompletableFuture.supplyAsync(
                            () -> fetchOne(productId, provider, timeoutMs, retryCount), executor))
                    .toList();

            List<Offer> offers = new ArrayList<>();
            List<ProviderError> errors = new ArrayList<>();

            for (CompletableFuture<ProviderOutcome> future : futures) {
                ProviderOutcome outcome = future.join();

                if (outcome.offer().isPresent()) {
                    offers.add(outcome.offer().get());
                } else {
                    errors.add(new ProviderError(
                            outcome.providerId(), outcome.error().orElse("Неизвестная ошибка")));
                }
            }

            return new ProviderQueryResult(offers, errors);
        } finally {
            executor.shutdownNow();
        }
    }

    private ProviderOutcome fetchOne(
            String productId, AppConfig.ProviderConfig provider, int timeoutMs, int retryCount) {
        try {
            ProviderClient client = new ProviderClient(provider, timeoutMs, retryCount);

            Offer offer = client.fetch(productId);

            return new ProviderOutcome(provider.id(), Optional.of(offer), Optional.empty());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();

            return new ProviderOutcome(provider.id(), Optional.empty(), Optional.of("Запрос прерван"));
        } catch (IOException exception) {
            return new ProviderOutcome(
                    provider.id(),
                    Optional.empty(),
                    Optional.ofNullable(exception.getMessage()).or(() -> Optional.of("Ошибка запроса")));
        }
    }

    private record ProviderOutcome(String providerId, Optional<Offer> offer, Optional<String> error) {}
}
