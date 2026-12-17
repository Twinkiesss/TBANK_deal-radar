package academy.dealradar.service;

import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
        JsonNode root = readHistory();
        JsonNode entries = root.path(productId);

        if (!entries.isArray() || entries.isEmpty()) {
            return Optional.empty();
        }

        JsonNode last = entries.get(entries.size() - 1);
        JsonNode price = last.get("priceMinor");

        if (price == null || !price.canConvertToLong()) {
            throw new IOException("Повреждена история цен товара " + productId);
        }

        return Optional.of(price.longValue());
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
