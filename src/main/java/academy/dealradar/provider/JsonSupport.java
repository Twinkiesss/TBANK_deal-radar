package academy.dealradar.provider;

import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;

final class JsonSupport {

    static final ObjectMapper MAPPER = new ObjectMapper();

    record OfferData(String title, long price, String currency, int deliveryDays, boolean available, String link) {}

    private JsonSupport() {}

    static JsonNode parse(String json) throws IOException {
        JsonNode root = MAPPER.readTree(json);

        if (root == null || !root.isObject()) {
            throw new IOException("Ответ провайдера должен быть JSON-объектом");
        }

        return root;
    }

    static JsonNode requiredObject(JsonNode parent, String field) throws IOException {
        JsonNode value = parent.get(field);

        if (value == null || !value.isObject()) {
            throw new IOException("Некорректный объект: " + field);
        }

        return value;
    }

    static JsonNode firstArrayElement(JsonNode parent, String field) throws IOException {
        JsonNode value = parent.get(field);

        if (value == null || !value.isArray() || value.isEmpty()) {
            throw new IOException("Нет предложений в поле " + field);
        }

        JsonNode first = value.get(0);

        if (first == null || !first.isObject()) {
            throw new IOException("Некорректный элемент массива: " + field);
        }

        return first;
    }

    static String requiredText(JsonNode parent, String field) throws IOException {
        JsonNode value = parent.get(field);

        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IOException("Некорректное текстовое поле: " + field);
        }

        return value.asText();
    }

    static long requiredLong(JsonNode parent, String field) throws IOException {
        JsonNode value = parent.get(field);

        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IOException("Некорректное числовое поле: " + field);
        }

        return value.longValue();
    }

    static int requiredInt(JsonNode parent, String field) throws IOException {
        JsonNode value = parent.get(field);

        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new IOException("Некорректное целочисленное поле: " + field);
        }

        return value.intValue();
    }

    static boolean requiredBoolean(JsonNode parent, String field) throws IOException {
        JsonNode value = parent.get(field);

        if (value == null || !value.isBoolean()) {
            throw new IOException("Некорректное логическое поле: " + field);
        }

        return value.booleanValue();
    }

    static Offer createOffer(String productId, String providerId, OfferData data) throws IOException {
        try {
            return new Offer(
                    productId,
                    providerId,
                    data.title(),
                    new Money(data.price(), data.currency()),
                    URI.create(data.link()),
                    data.available(),
                    data.deliveryDays());
        } catch (IllegalArgumentException exception) {
            throw new IOException("Некорректные данные предложения", exception);
        }
    }
}
