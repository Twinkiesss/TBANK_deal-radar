package academy.dealradar;

import academy.dealradar.config.AppConfig;
import academy.dealradar.config.ConfigLoader;
import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import academy.dealradar.notification.NotificationWriter;
import academy.dealradar.notification.WebhookNotifier;
import academy.dealradar.provider.ProviderResilienceSupport;
import academy.dealradar.report.HtmlReportWriter;
import academy.dealradar.report.MarkdownReportWriter;
import academy.dealradar.report.ProductReport;
import academy.dealradar.report.ReportWriter;
import academy.dealradar.report.RunReport;
import academy.dealradar.server.DealRadarHttpServer;
import academy.dealradar.service.AlertService;
import academy.dealradar.service.CurrencyConverter;
import academy.dealradar.service.OfferSelector;
import academy.dealradar.service.PriceAlert;
import academy.dealradar.service.PriceHistoryStore;
import academy.dealradar.service.PriceTrend;
import academy.dealradar.service.ProviderPollingService;
import academy.dealradar.service.ProviderQueryResult;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import org.jspecify.annotations.Nullable;

public final class Main {

    private static final Path DEFAULT_HISTORY = Path.of(".deal-radar-history.json");
    private static final Path DEFAULT_REPORT = Path.of("report.json");
    private static final Path DEFAULT_MARKDOWN_REPORT = Path.of("report.md");
    private static final Path DEFAULT_HTML_REPORT = Path.of("report.html");

    private Main() {}

    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    static int run(String[] args) {
        if (args.length == 0) {
            printWelcome();
            return 0;
        }

        CliOptions options = parseOptions(args);
        if (options == null) {
            return 2;
        }

        AppConfig config = loadConfig(options.configPath());
        if (config == null) {
            return 2;
        }

        ProviderResilienceSupport resilience =
                new ProviderResilienceSupport(options.rateLimitMs(), options.cacheTtlMs());
        CurrencyConverter converter = new CurrencyConverter(options.fxUrl(), config.timeoutMs());
        ProviderPollingService pollingService = new ProviderPollingService(resilience, converter, config.currency());

        Integer servePort = options.servePort();
        if (servePort != null) {
            return serve(servePort, config, options, pollingService);
        }

        List<AppConfig.ProductConfig> products = selectProductsSafely(config, options);
        if (products == null) {
            return 2;
        }

        return execute(config, products, options, pollingService);
    }

    private static int serve(int port, AppConfig config, CliOptions options, ProviderPollingService pollingService) {
        try {
            HttpServer server = DealRadarHttpServer.start(port, config, productId -> {
                try {
                    List<AppConfig.ProductConfig> targets = productId == null
                            ? config.products()
                            : config.products().stream()
                                    .filter(p -> p.id().equals(productId))
                                    .toList();
                    return runCheckCycle(config, targets, options, pollingService)
                            .report();
                } catch (IOException | InterruptedException exception) {
                    throw new IllegalStateException("Ошибка выполнения проверки: " + exception.getMessage(), exception);
                }
            });
            System.out.println("Deal Radar HTTP-сервер запущен на порту "
                    + server.getAddress().getPort());
            Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
            new CountDownLatch(1).await();
            return 0;
        } catch (IOException exception) {
            System.err.println("Не удалось запустить HTTP-сервер: " + exception.getMessage());
            return 1;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return 0;
        }
    }

    private static void printWelcome() {
        System.out.println("Deal Radar");
        System.out.println("Мониторинг цен товаров.");
        System.out.println("Использование:");
        System.out.println("  --config <путь> --product <id>");
        System.out.println("  --config <путь> --all");
    }

    private static @Nullable CliOptions parseOptions(String[] args) {
        try {
            return parseArguments(args);
        } catch (IllegalArgumentException exception) {
            System.err.println("Ошибка аргументов: " + exception.getMessage());
            return null;
        }
    }

    private static @Nullable AppConfig loadConfig(String configPath) {
        try {
            return ConfigLoader.load(Path.of(configPath));
        } catch (IOException | IllegalArgumentException exception) {
            System.err.println("Ошибка конфигурации: " + exception.getMessage());
            return null;
        }
    }

    private static @Nullable List<AppConfig.ProductConfig> selectProductsSafely(AppConfig config, CliOptions options) {
        try {
            return selectProducts(config, options);
        } catch (IllegalArgumentException exception) {
            System.err.println("Ошибка: " + exception.getMessage());
            return null;
        }
    }

    private static int execute(
            AppConfig config,
            List<AppConfig.ProductConfig> products,
            CliOptions options,
            ProviderPollingService pollingService) {
        try {
            CycleResult cycle = runCheckCycle(config, products, options, pollingService);
            printSummary(
                    products.size(),
                    cycle.alertsCount(),
                    cycle.report().status(),
                    options.notifyFile(),
                    options.webhookUri());
            return cycle.hasSuccessfulProvider() ? 0 : 1;
        } catch (IOException exception) {
            System.err.println("Ошибка записи истории или отчёта: " + exception.getMessage());
            return 1;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            System.err.println("Выполнение прервано");
            return 1;
        }
    }

    private static CycleResult runCheckCycle(
            AppConfig config,
            List<AppConfig.ProductConfig> products,
            CliOptions options,
            ProviderPollingService pollingService)
            throws IOException, InterruptedException {
        PriceHistoryStore history = new PriceHistoryStore(DEFAULT_HISTORY);
        List<ProductReport> productReports = new ArrayList<>();
        List<PriceAlert> allAlerts = new ArrayList<>();
        boolean hasSuccessfulProvider = false;

        for (AppConfig.ProductConfig product : products) {
            boolean successful = processProduct(config, product, pollingService, history, productReports, allAlerts);
            hasSuccessfulProvider = hasSuccessfulProvider || successful;
        }

        String status = hasSuccessfulProvider ? "SUCCESS" : "FAILED";
        RunReport report = new RunReport(Instant.now().toString(), productReports, status);

        ReportWriter.write(DEFAULT_REPORT, report);
        MarkdownReportWriter.write(DEFAULT_MARKDOWN_REPORT, report);
        HtmlReportWriter.write(DEFAULT_HTML_REPORT, report);

        if (options.notifyFile() != null) {
            NotificationWriter.append(options.notifyFile(), allAlerts);
        }
        if (options.webhookUri() != null) {
            WebhookNotifier.send(options.webhookUri(), allAlerts, config.timeoutMs());
        }

        return new CycleResult(report, allAlerts.size(), hasSuccessfulProvider);
    }

    private static boolean processProduct(
            AppConfig config,
            AppConfig.ProductConfig product,
            ProviderPollingService pollingService,
            PriceHistoryStore history,
            List<ProductReport> productReports,
            List<PriceAlert> allAlerts)
            throws IOException {

        printProductHeader(product.id());

        ProviderQueryResult result =
                pollingService.fetchAll(product.id(), config.providers(), config.timeoutMs(), config.retryCount());

        printProviderStatuses(config.providers(), result);

        Optional<Offer> bestOffer = OfferSelector.selectBest(result.offers(), config.currency());
        Optional<Long> previousPrice = history.previousBestPrice(product.id());
        Money targetPrice = new Money(product.targetPriceMinor(), config.currency());

        List<PriceAlert> alerts = createAlerts(product.id(), bestOffer, targetPrice, previousPrice);

        allAlerts.addAll(alerts);

        printOffers(result.offers());
        printBestOffer(bestOffer, targetPrice);
        printAlerts(alerts);

        PriceTrend trend = null;
        if (bestOffer.isPresent()) {
            Offer best = bestOffer.get();
            trend = history.calculateTrend(product.id(), best.price().amountMinor())
                    .orElse(null);
            history.append(best);
        }

        productReports.add(new ProductReport(
                product.id(), result.offers(), bestOffer.orElse(null), alerts, result.providerErrors(), trend));

        return !result.offers().isEmpty();
    }

    private static void printProductHeader(String productId) {
        System.out.println();
        System.out.println("==================================");
        System.out.println("Deal Radar: " + productId);
        System.out.println("==================================");
    }

    private static List<PriceAlert> createAlerts(
            String productId, Optional<Offer> bestOffer, Money targetPrice, Optional<Long> previousPrice) {
        return bestOffer
                .map(best -> AlertService.createAlerts(productId, targetPrice, Optional.of(best), previousPrice))
                .orElseGet(List::of);
    }

    private static void printSummary(
            int productCount, int alertCount, String status, @Nullable Path notifyFile, @Nullable URI webhookUri) {
        System.out.println();
        System.out.println("==================================");
        System.out.println("ИТОГ");
        System.out.println("==================================");
        System.out.println("Обработано товаров: " + productCount);
        System.out.println("Алертов: " + alertCount);
        System.out.println("JSON-отчёт: " + DEFAULT_REPORT.toAbsolutePath());
        System.out.println("Markdown-отчёт: " + DEFAULT_MARKDOWN_REPORT.toAbsolutePath());
        System.out.println("HTML-отчёт: " + DEFAULT_HTML_REPORT.toAbsolutePath());
        System.out.println("Статус: " + status);

        if (notifyFile != null) {
            System.out.println("Уведомления: " + notifyFile.toAbsolutePath());
        }
        if (webhookUri != null) {
            System.out.println("Webhook: " + webhookUri);
        }
    }

    private static CliOptions parseArguments(String[] args) {
        ArgumentBuilder builder = new ArgumentBuilder();
        Iterator<String> arguments = List.of(args).iterator();

        while (arguments.hasNext()) {
            String argument = arguments.next();
            parseArgument(argument, arguments, builder);
        }

        return builder.build();
    }

    private static void parseArgument(String argument, Iterator<String> arguments, ArgumentBuilder builder) {
        switch (argument) {
            case "--config" -> builder.configPath = readValue("--config", arguments);
            case "--product" -> builder.productId = readValue("--product", arguments);
            case "--all" -> builder.all = true;
            case "--notify-file" -> builder.notifyFile = readValue("--notify-file", arguments);
            case "--webhook-url" -> builder.webhookUrl = readValue("--webhook-url", arguments);
            case "--fx-url" -> builder.fxUrl = readValue("--fx-url", arguments);
            case "--rate-limit-ms" -> builder.rateLimitMs = parseNonNegativeLong("--rate-limit-ms", arguments);
            case "--cache-ttl-ms" -> builder.cacheTtlMs = parseNonNegativeLong("--cache-ttl-ms", arguments);
            case "--serve-port" -> builder.servePort = parseNonNegativeInt("--serve-port", arguments);
            default -> throw new IllegalArgumentException("Неизвестный аргумент: " + argument);
        }
    }

    private static long parseNonNegativeLong(String option, Iterator<String> arguments) {
        String raw = readValue(option, arguments);
        try {
            long value = Long.parseLong(raw);
            if (value < 0) {
                throw new IllegalArgumentException(option + " не может быть отрицательным");
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Некорректное число для " + option + ": " + raw);
        }
    }

    private static int parseNonNegativeInt(String option, Iterator<String> arguments) {
        String raw = readValue(option, arguments);
        try {
            int value = Integer.parseInt(raw);
            if (value < 0) {
                throw new IllegalArgumentException(option + " не может быть отрицательным");
            }
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Некорректное число для " + option + ": " + raw);
        }
    }

    private static String readValue(String option, Iterator<String> arguments) {
        if (!arguments.hasNext()) {
            throw new IllegalArgumentException("Не указано значение " + option);
        }
        return arguments.next();
    }

    private static List<AppConfig.ProductConfig> selectProducts(AppConfig config, CliOptions options) {
        if (options.all()) {
            return config.products();
        }

        return config.products().stream()
                .filter(product -> product.id().equals(options.productId()))
                .findFirst()
                .map(List::of)
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный товар: " + options.productId()));
    }

    private static void printProviderStatuses(List<AppConfig.ProviderConfig> providers, ProviderQueryResult result) {
        for (AppConfig.ProviderConfig provider : providers) {
            var error = result.providerErrors().stream()
                    .filter(item -> item.providerId().equals(provider.id()))
                    .findFirst();

            if (error.isPresent()) {
                System.out.println(provider.id() + " -> ERROR: " + error.get().message());
            } else {
                System.out.println(provider.id() + " -> OK");
            }
        }

        System.out.println("Успешных ответов: " + result.offers().size());
        System.out.println("Ошибок провайдеров: " + result.providerErrors().size());
    }

    private static void printOffers(List<Offer> offers) {
        System.out.println();
        System.out.println("Полученные предложения:");

        for (Offer offer : offers) {
            System.out.println(offer.providerId()
                    + " | "
                    + offer.price().format()
                    + " | доставка "
                    + offer.deliveryDays()
                    + " дн."
                    + " | наличие: "
                    + (offer.available() ? "есть" : "нет"));
        }
    }

    private static void printBestOffer(Optional<Offer> bestOffer, Money targetPrice) {
        System.out.println();

        if (bestOffer.isEmpty()) {
            System.out.println("Нет доступных предложений.");
            return;
        }

        Offer offer = bestOffer.get();

        System.out.println("Лучшее предложение: " + offer.providerId());
        System.out.println("Название: " + offer.title());
        System.out.println("Цена: " + offer.price().format());
        System.out.println("Доставка: " + offer.deliveryDays() + " дн.");
        System.out.println("Ссылка: " + offer.url());
        System.out.println("Целевая цена: " + targetPrice.format());
    }

    private static void printAlerts(List<PriceAlert> alerts) {
        if (alerts.isEmpty()) {
            System.out.println("Новых алертов нет.");
            return;
        }

        for (PriceAlert alert : alerts) {
            System.out.println();
            System.out.println("АЛЕРТ: " + alert.type());
            System.out.println(alert.message());
            System.out.println("Провайдер: " + alert.providerId());
        }
    }

    private record CycleResult(RunReport report, int alertsCount, boolean hasSuccessfulProvider) {}

    private record CliOptions(
            String configPath,
            @Nullable String productId,
            boolean all,
            @Nullable Path notifyFile,
            @Nullable URI webhookUri,
            @Nullable String fxUrl,
            long rateLimitMs,
            long cacheTtlMs,
            @Nullable Integer servePort) {}

    private static final class ArgumentBuilder {
        private @Nullable String configPath;
        private @Nullable String productId;
        private @Nullable String notifyFile;
        private @Nullable String webhookUrl;
        private @Nullable String fxUrl;
        private long rateLimitMs;
        private long cacheTtlMs;
        private @Nullable Integer servePort;
        private boolean all;

        private CliOptions build() {
            if (configPath == null || configPath.isBlank()) {
                throw new IllegalArgumentException("Необходимо указать --config");
            }

            if (servePort == null && all == (productId != null)) {
                throw new IllegalArgumentException("Укажите ровно один режим: --product или --all");
            }

            if (productId != null && productId.isBlank()) {
                throw new IllegalArgumentException("Пустой идентификатор товара");
            }

            Path notificationPath = notifyFile == null ? null : Path.of(notifyFile);
            URI webhookUri = webhookUrl == null ? null : URI.create(webhookUrl);

            return new CliOptions(
                    configPath,
                    productId,
                    all,
                    notificationPath,
                    webhookUri,
                    fxUrl,
                    rateLimitMs,
                    cacheTtlMs,
                    servePort);
        }
    }
}
