package academy.dealradar.service;

import academy.dealradar.model.Offer;
import java.util.List;

public record ProviderQueryResult(List<Offer> offers, List<ProviderError> providerErrors) {

    public ProviderQueryResult {
        offers = List.copyOf(offers);
        providerErrors = List.copyOf(providerErrors);
    }
}
