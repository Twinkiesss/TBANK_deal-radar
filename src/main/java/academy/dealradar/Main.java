package academy.dealradar;

import academy.dealradar.config.AppConfig;
import academy.dealradar.config.ConfigLoader;
import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import academy.dealradar.notification.NotificationWriter;
import academy.dealradar.report.ProductReport;
import academy.dealradar.report.ReportWriter;
import academy.dealradar.report.RunReport;
import academy.dealradar.service.AlertService;
import academy.dealradar.service.OfferSelector;
import academy.dealradar.service.PriceAlert;
import academy.dealradar.service.PriceHistoryStore;
import academy.dealradar.service.ProviderPollingService;
import academy.dealradar.service.ProviderQueryResult;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public final class Main {

    private static final Path DEFAULT_HISTORY = Path.of(".deal-radar-history.json");
    private static final Path DEFAULT_REPORT = Path.of("report.json");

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

        List<AppConfig.ProductConfig> products = selectProductsSafely(config, options);
        if (products == null) {
            return 2;
        }

        return execute(config, products, options);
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

    private static int execute(AppConfig config, List<AppConfig.ProductConfig> products, CliOptions options) {
        PriceHistoryStore history = new PriceHistoryStore(DEFAULT_HISTORY);
        List<ProductReport> productReports = new ArrayList<>();
        List<PriceAlert> allAlerts = new ArrayList<>();
        ProviderPollingService pollingService = new ProviderPollingService();
        boolean hasSuccessfulProvider = false;

        try {
            for (AppConfig.ProductConfig product : products) {
                boolean successful =
                        processProduct(config, product, pollingService, history, productReports, allAlerts);
                hasSuccessfulProvider = hasSuccessfulProvider || successful;
            }

            return finishRun(products, options, productReports, allAlerts, hasSuccessfulProvider);
        } catch (IOException exception) {
            System.err.println("Ошибка записи истории или отчёта: " + exception.getMessage());
            return 1;
        }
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

        if (bestOffer.isPresent()) {
            history.append(bestOffer.get());
        }

        productReports.add(new ProductReport(
                product.id(), result.offers(), bestOffer.orElse(null), alerts, result.providerErrors()));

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

    private static int finishRun(
            List<AppConfig.ProductConfig> products,
            CliOptions options,
            List<ProductReport> productReports,
            List<PriceAlert> allAlerts,
            boolean hasSuccessfulProvider)
            throws IOException {

        String status = hasSuccessfulProvider ? "SUCCESS" : "FAILED";
        RunReport report = new RunReport(Instant.now().toString(), productReports, status);

        ReportWriter.write(DEFAULT_REPORT, report);

        if (options.notifyFile() != null) {
            NotificationWriter.append(options.notifyFile(), allAlerts);
        }

        printSummary(products.size(), allAlerts.size(), status, options.notifyFile());

        return hasSuccessfulProvider ? 0 : 1;
    }

    private static void printSummary(int productCount, int alertCount, String status, @Nullable Path notifyFile) {
        System.out.println();
        System.out.println("==================================");
        System.out.println("ИТОГ");
        System.out.println("==================================");
        System.out.println("Обработано товаров: " + productCount);
        System.out.println("Алертов: " + alertCount);
        System.out.println("JSON-отчёт: " + DEFAULT_REPORT.toAbsolutePath());
        System.out.println("Статус: " + status);

        if (notifyFile != null) {
            System.out.println("Уведомления: " + notifyFile.toAbsolutePath());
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
            default -> throw new IllegalArgumentException("Неизвестный аргумент: " + argument);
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

    private record CliOptions(
            String configPath,
            @Nullable String productId,
            boolean all,
            @Nullable Path notifyFile) {}

    private static final class ArgumentBuilder {
        private @Nullable String configPath;
        private @Nullable String productId;
        private @Nullable String notifyFile;
        private boolean all;

        private CliOptions build() {
            if (configPath == null || configPath.isBlank()) {
                throw new IllegalArgumentException("Необходимо указать --config");
            }

            if (all == (productId != null)) {
                throw new IllegalArgumentException("Укажите ровно один режим: --product или --all");
            }

            if (productId != null && productId.isBlank()) {
                throw new IllegalArgumentException("Пустой идентификатор товара");
            }

            Path notificationPath = notifyFile == null ? null : Path.of(notifyFile);

            return new CliOptions(configPath, productId, all, notificationPath);
        }
    }
}
