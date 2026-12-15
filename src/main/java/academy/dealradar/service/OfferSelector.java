package academy.dealradar.service;

import academy.dealradar.model.Offer;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class OfferSelector {

    private OfferSelector() {}

    public static Optional<Offer> selectBest(List<Offer> offers, String currency) {
        if (offers == null || offers.isEmpty()) {
            return Optional.empty();
        }

        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Валюта не задана");
        }

        return offers.stream()
                .filter(Offer::available)
                .filter(offer -> offer.price().currency().equalsIgnoreCase(currency))
                .min(Comparator.comparingLong((Offer offer) -> offer.price().amountMinor())
                        .thenComparingInt(Offer::deliveryDays)
                        .thenComparing(Offer::providerId));
    }
}
