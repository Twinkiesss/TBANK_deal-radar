package academy.dealradar.config;

import java.net.URI;
import java.util.List;
import java.util.Locale;

public record AppConfig(
        int timeoutMs, int retryCount, String currency, List<ProviderConfig> providers, List<ProductConfig> products) {
    public AppConfig {
        if (timeoutMs <= 0) {
            throw new IllegalArgumentException("timeoutMs должен быть больше нуля");
        }
        if (retryCount < 0) {
            throw new IllegalArgumentException("retryCount не может быть отрицательным");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Валюта не задана");
        }
        currency = currency.trim().toUpperCase(Locale.ROOT);

        if (providers == null || providers.isEmpty()) {
            throw new IllegalArgumentException("Список providers не должен быть пустым");
        }
        if (products == null || products.isEmpty()) {
            throw new IllegalArgumentException("Список products не должен быть пустым");
        }
        if (providers.stream().anyMatch(provider -> provider == null)) {
            throw new IllegalArgumentException("Список providers содержит null");
        }
        if (products.stream().anyMatch(product -> product == null)) {
            throw new IllegalArgumentException("Список products содержит null");
        }

        providers = List.copyOf(providers);
        products = List.copyOf(products);
    }

    public record ProviderConfig(String id, String url) {
        public ProviderConfig {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("Не задан id провайдера");
            }
            if (url == null || url.isBlank()) {
                throw new IllegalArgumentException("Не задан url провайдера");
            }

            URI uri = URI.create(url);
            String scheme = uri.getScheme();

            if (!uri.isAbsolute()
                    || scheme == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                throw new IllegalArgumentException("URL должен использовать HTTP или HTTPS");
            }
        }
    }

    public record ProductConfig(String id, long targetPriceMinor) {
        public ProductConfig {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("Не задан id товара");
            }
            if (targetPriceMinor < 0) {
                throw new IllegalArgumentException("Целевая цена не может быть отрицательной");
            }
        }
    }
}
