package academy.dealradar.provider;

public final class ProviderAdapters {

    private ProviderAdapters() {}

    public static ProviderAdapter forProvider(String providerId) {
        return switch (providerId) {
            case "provider-a" -> new ProviderAAdapter();
            case "provider-b" -> new ProviderBAdapter();
            case "provider-c" -> new ProviderCAdapter();
            default -> throw new IllegalArgumentException("Неизвестный провайдер: " + providerId);
        };
    }
}
