package academy.dealradar.service;

public record ProviderError(String providerId, String message) {
    public ProviderError {
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("Не задан providerId");
        }

        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Не задано описание ошибки");
        }
    }
}
