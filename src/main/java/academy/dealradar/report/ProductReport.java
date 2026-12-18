package academy.dealradar.report;

import academy.dealradar.model.Offer;
import academy.dealradar.service.PriceAlert;
import academy.dealradar.service.PriceTrend;
import academy.dealradar.service.ProviderError;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record ProductReport(
        String productId,
        List<Offer> offers,
        @Nullable Offer bestOffer,
        List<PriceAlert> alerts,
        List<ProviderError> providerErrors,
        @Nullable PriceTrend trend) {
    public ProductReport(
            String productId,
            List<Offer> offers,
            @Nullable Offer bestOffer,
            List<PriceAlert> alerts,
            List<ProviderError> providerErrors) {
        this(productId, offers, bestOffer, alerts, providerErrors, null);
    }

    public ProductReport {
        offers = List.copyOf(offers);
        alerts = List.copyOf(alerts);
        providerErrors = List.copyOf(providerErrors);
    }
}
