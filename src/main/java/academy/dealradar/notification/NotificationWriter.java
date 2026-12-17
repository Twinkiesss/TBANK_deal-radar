package academy.dealradar.notification;

import academy.dealradar.service.PriceAlert;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;

public final class NotificationWriter {

    private NotificationWriter() {}

    public static void append(Path path, List<PriceAlert> alerts) throws IOException {
        if (path == null) {
            throw new IllegalArgumentException("Путь к уведомлениям не задан");
        }

        if (alerts == null || alerts.isEmpty()) {
            return;
        }

        Path parent = path.toAbsolutePath().getParent();

        if (parent != null) {
            Files.createDirectories(parent);
        }

        StringBuilder content = new StringBuilder();

        for (PriceAlert alert : alerts) {
            content.append("[%s] %s | товар: %s | цена: %s | провайдер: %s%n"
                    .formatted(
                            alert.type(),
                            alert.message(),
                            alert.productId(),
                            alert.price().format(),
                            alert.providerId()));
        }

        Files.writeString(path, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
