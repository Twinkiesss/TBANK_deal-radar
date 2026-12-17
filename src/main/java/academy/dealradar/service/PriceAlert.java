package academy.dealradar.service;

import academy.dealradar.model.Money;

public record PriceAlert(String type, String productId, Money price, String providerId, String message) {

    public PriceAlert {
        if (type == null || type.isBlank()) {
            throw new IllegalArgumentException("Тип алерта не задан");
        }
        if (productId == null || productId.isBlank()) {
            throw new IllegalArgumentException("Товар не задан");
        }
        if (price == null) {
            throw new IllegalArgumentException("Цена не задана");
        }
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("Провайдер не задан");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Сообщение не задано");
        }
    }
}
