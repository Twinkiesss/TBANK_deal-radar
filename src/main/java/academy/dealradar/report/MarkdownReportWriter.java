package academy.dealradar.report;

import academy.dealradar.model.Offer;
import academy.dealradar.service.PriceAlert;
import academy.dealradar.service.PriceTrend;
import academy.dealradar.service.ProviderError;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;

public final class MarkdownReportWriter {

    private MarkdownReportWriter() {}

    public static void write(Path path, RunReport report) throws IOException {
        if (path == null || report == null) {
            throw new IllegalArgumentException("Не заданы данные отчёта");
        }

        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        StringBuilder md = new StringBuilder();
        md.append("# Отчёт Deal Radar\n\n");
        md.append("- **Время запуска:** ").append(report.generatedAt()).append('\n');
        md.append("- **Статус:** ").append(report.status()).append("\n\n");

        for (ProductReport product : report.products()) {
            appendProductSection(md, product);
        }

        Files.writeString(path, md.toString(), StandardCharsets.UTF_8);
    }

    private static void appendProductSection(StringBuilder md, ProductReport product) {
        md.append("## Товар: `").append(product.productId()).append("`\n\n");

        appendBestOffer(md, product.bestOffer());
        appendTrend(md, product.trend());
        appendOffers(md, product);
        appendAlerts(md, product);
        appendErrors(md, product);
    }

    private static void appendBestOffer(StringBuilder md, @Nullable Offer best) {
        md.append("### Лучшее предложение\n\n");
        if (best == null) {
            md.append("Нет доступных предложений.\n\n");
            return;
        }

        md.append("- **Провайдер:** ").append(best.providerId()).append('\n');
        md.append("- **Название:** ").append(best.title()).append('\n');
        md.append("- **Цена:** ").append(best.price().format()).append('\n');
        md.append("- **Доставка:** ").append(best.deliveryDays()).append(" дн.\n");
        md.append("- **Ссылка:** ").append(best.url()).append("\n\n");
    }

    private static void appendTrend(StringBuilder md, @Nullable PriceTrend trend) {
        if (trend == null) {
            return;
        }
        md.append("### Динамика цен\n\n");
        md.append("- **Замеров:** ").append(trend.samplesCount()).append('\n');
        md.append("- **Минимум:** ").append(trend.minPriceMinor()).append(" коп.\n");
        md.append("- **Максимум:** ").append(trend.maxPriceMinor()).append(" коп.\n");
        md.append("- **Средняя:** ").append(trend.avgPriceMinor()).append(" коп.\n");
        md.append("- **Изменение от предыдущей:** ")
                .append(trend.deltaFromPreviousMinor())
                .append(" коп.\n\n");
    }

    private static void appendOffers(StringBuilder md, ProductReport product) {
        md.append("### Все предложения\n\n");
        if (product.offers().isEmpty()) {
            md.append("Предложения не получены.\n\n");
            return;
        }

        md.append("| Провайдер | Название | Цена | Доставка | В наличии |\n");
        md.append("|---|---|---|---|---|\n");
        for (Offer offer : product.offers()) {
            md.append("| ")
                    .append(offer.providerId())
                    .append(" | ")
                    .append(offer.title())
                    .append(" | ")
                    .append(offer.price().format())
                    .append(" | ")
                    .append(offer.deliveryDays())
                    .append(" дн. | ")
                    .append(offer.available() ? "да" : "нет")
                    .append(" |\n");
        }
        md.append('\n');
    }

    private static void appendAlerts(StringBuilder md, ProductReport product) {
        md.append("### Алерты\n\n");
        if (product.alerts().isEmpty()) {
            md.append("Алертов нет.\n\n");
            return;
        }

        for (PriceAlert alert : product.alerts()) {
            md.append("- **")
                    .append(alert.type())
                    .append(":** ")
                    .append(alert.message())
                    .append(" (")
                    .append(alert.providerId())
                    .append(")\n");
        }
        md.append('\n');
    }

    private static void appendErrors(StringBuilder md, ProductReport product) {
        md.append("### Ошибки провайдеров\n\n");
        if (product.providerErrors().isEmpty()) {
            md.append("Ошибок нет.\n\n");
            return;
        }

        for (ProviderError error : product.providerErrors()) {
            md.append("- **")
                    .append(error.providerId())
                    .append(":** ")
                    .append(error.message())
                    .append('\n');
        }
        md.append('\n');
    }
}
