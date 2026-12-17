package academy.dealradar.service;

import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class AlertService {

    private AlertService() {}

    public static List<PriceAlert> createAlerts(
            String productId, Money targetPrice, Optional<Offer> bestOffer, Optional<Long> previousPrice) {

        List<PriceAlert> alerts = new ArrayList<>();

        if (bestOffer.isEmpty()) {
            return List.of();
        }

        Offer best = bestOffer.get();
        Money currentPrice = best.price();

        if (currentPrice.compareTo(targetPrice) <= 0) {
            alerts.add(new PriceAlert(
                    "target_price_reached",
                    productId,
                    currentPrice,
                    best.providerId(),
                    "Цена достигла целевого значения: " + currentPrice.format()));
        }

        if (previousPrice.isPresent() && currentPrice.amountMinor() < previousPrice.get()) {

            alerts.add(new PriceAlert(
                    "price_drop",
                    productId,
                    currentPrice,
                    best.providerId(),
                    "Цена снизилась до " + currentPrice.format()));
        }

        return List.copyOf(alerts);
    }
}
