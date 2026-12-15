package academy.dealradar.model;

import java.net.URI;
import java.util.Objects;

public record Offer(
        String productId, String providerId, String title, Money price, URI url, boolean available, int deliveryDays) {
    public Offer {
        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException("Не задан productId");
        }

        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("Не задан providerId");
        }

        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Не задано название товара");
        }

        Objects.requireNonNull(price, "Цена не может быть null");
        Objects.requireNonNull(url, "Ссылка не может быть null");

        if (!url.isAbsolute()) {
            throw new IllegalArgumentException("Ссылка должна быть абсолютной");
        }

        if (deliveryDays < 0) {
            throw new IllegalArgumentException("Срок доставки не может быть отрицательным");
        }
    }
}
