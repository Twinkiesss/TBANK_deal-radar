package academy.dealradar.service;

import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class PriceHistoryStore {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Path path;

    public PriceHistoryStore(Path path) {
        if (path == null) {
            throw new IllegalArgumentException("Путь к истории не задан");
        }
        this.path = path;
    }

    public Optional<Long> previousBestPrice(String productId) throws IOException {
        List<Long> prices = allPrices(productId);
        if (prices.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(prices.get(prices.size() - 1));
    }

    public Optional<PriceTrend> calculateTrend(String productId, long currentPriceMinor) throws IOException {
        List<Long> prices = allPrices(productId);
        if (prices.isEmpty()) {
            return Optional.of(new PriceTrend(1, currentPriceMinor, currentPriceMinor, currentPriceMinor, 0L, 0L));
        }

        long min = currentPriceMinor;
        long max = currentPriceMinor;
        long sum = currentPriceMinor;

        for (long price : prices) {
            min = Math.min(min, price);
            max = Math.max(max, price);
            sum += price;
        }

        int count = prices.size() + 1;
        long avg = sum / count;
        long previous = prices.get(prices.size() - 1);
        long first = prices.get(0);

        return Optional.of(
                new PriceTrend(count, min, max, avg, currentPriceMinor - previous, currentPriceMinor - first));
    }

    private List<Long> allPrices(String productId) throws IOException {
        JsonNode root = readHistory();
        JsonNode entries = root.path(productId);

        if (!entries.isArray() || entries.isEmpty()) {
            return List.of();
        }

        List<Long> result = new ArrayList<>(entries.size());
        for (JsonNode entry : entries) {
            JsonNode price = entry.get("priceMinor");
            if (price == null || !price.canConvertToLong()) {
                throw new IOException("Повреждена история цен товара " + productId);
            }
            result.add(price.longValue());
        }
        return result;
    }

    public void append(Offer offer) throws IOException {
        if (offer == null) {
            throw new IllegalArgumentException("Предложение не задано");
        }

        ObjectNode root = readHistory();
        JsonNode existing = root.get(offer.productId());

        ArrayNode entries;

        if (existing instanceof ArrayNode array) {
            entries = array;
        } else {
            entries = MAPPER.createArrayNode();
            root.set(offer.productId(), entries);
        }

        ObjectNode entry = MAPPER.createObjectNode();
        entry.put("timestamp", java.time.Instant.now().toString());
        entry.put("priceMinor", offer.price().amountMinor());
        entry.put("currency", offer.price().currency());
        entry.put("providerId", offer.providerId());

        entries.add(entry);

        Path parent = path.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        MAPPER.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), root);
    }

    private ObjectNode readHistory() throws IOException {
        if (!Files.exists(path)) {
            return MAPPER.createObjectNode();
        }

        JsonNode root = MAPPER.readTree(path.toFile());

        if (!(root instanceof ObjectNode object)) {
            throw new IOException("Файл истории имеет некорректный формат");
        }

        return object;
    }
}
