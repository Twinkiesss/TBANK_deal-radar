package academy.dealradar.report;

import academy.dealradar.model.Offer;
import academy.dealradar.service.PriceAlert;
import academy.dealradar.service.PriceTrend;
import academy.dealradar.service.ProviderError;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class HtmlReportWriter {

    private HtmlReportWriter() {}

    public static void write(Path path, RunReport report) throws IOException {
        if (path == null || report == null) {
            throw new IllegalArgumentException("Не заданы данные отчёта");
        }

        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        StringBuilder html = new StringBuilder();
        html.append("""
                <!DOCTYPE html>
                <html lang="ru">
                <head>
                  <meta charset="UTF-8">
                  <title>Deal Radar — Отчёт</title>
                  <style>
                    body { font-family: -apple-system, BlinkMacSystemFont, sans-serif; margin: 2rem; color: #1f2937; }
                    h1, h2, h3 { color: #111827; }
                    table { border-collapse: collapse; width: 100%; margin-bottom: 1.5rem; }
                    th, td { border: 1px solid #d1d5db; padding: 0.6rem 0.8rem; text-align: left; }
                    th { background: #f3f4f6; }
                    .badge-ok { color: #065f46; background: #d1fae5; padding: 0.2rem 0.5rem; border-radius: 4px; }
                    .badge-err { color: #991b1b; background: #fee2e2; padding: 0.2rem 0.5rem; border-radius: 4px; }
                    .card { border: 1px solid #e5e7eb; border-radius: 8px; padding: 1.2rem; margin-bottom: 1.5rem; }
                  </style>
                </head>
                <body>
                  <h1>Отчёт Deal Radar</h1>
                """);

        html.append("<p><strong>Время запуска:</strong> ")
                .append(escape(report.generatedAt()))
                .append(" | <strong>Статус:</strong> <span class=\"")
                .append("SUCCESS".equals(report.status()) ? "badge-ok" : "badge-err")
                .append("\">")
                .append(escape(report.status()))
                .append("</span></p>\n");

        for (ProductReport product : report.products()) {
            appendProduct(html, product);
        }

        html.append("</body>\n</html>\n");
        Files.writeString(path, html.toString(), StandardCharsets.UTF_8);
    }

    private static void appendProduct(StringBuilder html, ProductReport product) {
        html.append("<div class=\"card\">\n");
        html.append("<h2>Товар: ").append(escape(product.productId())).append("</h2>\n");

        Offer best = product.bestOffer();
        if (best == null) {
            html.append("<p>Нет доступных предложений.</p>\n");
        } else {
            html.append("<p><strong>Лучшее предложение:</strong> ")
                    .append(escape(best.providerId()))
                    .append(" — ")
                    .append(escape(best.price().format()))
                    .append(" (доставка ")
                    .append(best.deliveryDays())
                    .append(" дн.) — <a href=\"")
                    .append(escape(best.url().toString()))
                    .append("\">перейти</a></p>\n");
        }

        PriceTrend trend = product.trend();
        if (trend != null) {
            html.append("<p><strong>Динамика цен (замеров: ")
                    .append(trend.samplesCount())
                    .append("):</strong> мин ")
                    .append(trend.minPriceMinor())
                    .append(", макс ")
                    .append(trend.maxPriceMinor())
                    .append(", средн. ")
                    .append(trend.avgPriceMinor())
                    .append(", изм. от пред. ")
                    .append(trend.deltaFromPreviousMinor())
                    .append(" коп.</p>\n");
        }

        appendOffersTable(html, product);
        appendAlertsAndErrors(html, product);
        html.append("</div>\n");
    }

    private static void appendOffersTable(StringBuilder html, ProductReport product) {
        if (product.offers().isEmpty()) {
            return;
        }
        html.append(
                "<table><thead><tr><th>Провайдер</th><th>Название</th><th>Цена</th><th>Доставка</th><th>В наличии</th></tr></thead><tbody>\n");
        for (Offer offer : product.offers()) {
            html.append("<tr><td>")
                    .append(escape(offer.providerId()))
                    .append("</td><td>")
                    .append(escape(offer.title()))
                    .append("</td><td>")
                    .append(escape(offer.price().format()))
                    .append("</td><td>")
                    .append(offer.deliveryDays())
                    .append(" дн.</td><td>")
                    .append(offer.available() ? "да" : "нет")
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table>\n");
    }

    private static void appendAlertsAndErrors(StringBuilder html, ProductReport product) {
        if (!product.alerts().isEmpty()) {
            html.append("<h3>Алерты</h3><ul>\n");
            for (PriceAlert alert : product.alerts()) {
                html.append("<li><strong>")
                        .append(escape(alert.type()))
                        .append(":</strong> ")
                        .append(escape(alert.message()))
                        .append(" (")
                        .append(escape(alert.providerId()))
                        .append(")</li>\n");
            }
            html.append("</ul>\n");
        }

        if (!product.providerErrors().isEmpty()) {
            html.append("<h3>Ошибки провайдеров</h3><ul>\n");
            for (ProviderError error : product.providerErrors()) {
                html.append("<li><strong>")
                        .append(escape(error.providerId()))
                        .append(":</strong> ")
                        .append(escape(error.message()))
                        .append("</li>\n");
            }
            html.append("</ul>\n");
        }
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
