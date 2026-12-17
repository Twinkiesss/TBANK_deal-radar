package academy.dealradar;

import academy.dealradar.config.AppConfig;
import academy.dealradar.config.ConfigLoader;
import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import academy.dealradar.service.OfferSelector;
import academy.dealradar.service.ProviderPollingService;
import academy.dealradar.service.ProviderQueryResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Main {

    private static final Logger LOG = LoggerFactory.getLogger(Main.class);

    private Main() {}

    public static void main(String[] args) {
        int exitCode = run(args);

        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    static int run(String[] args) {
        LOG.debug("Аргументы запуска: {}", String.join(" ", args));

        if (args.length == 0) {
            printWelcome();
            return 0;
        }

        try {
            CliOptions options = parseArguments(args);
            return execute(options);

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            System.err.println("Запрос прерван");
            return 1;

        } catch (IOException exception) {
            LOG.error("Ошибка чтения конфигурации", exception);
            System.err.println("Ошибка: " + exception.getMessage());
            return 1;

        } catch (IllegalArgumentException exception) {
            System.err.println("Ошибка: " + exception.getMessage());
            return 2;
        }
    }

    private static CliOptions parseArguments(String[] args) {
        String configPath = null;
        String productId = null;

        Iterator<String> iterator = List.of(args).iterator();

        while (iterator.hasNext()) {
            String argument = iterator.next();

            if ("--config".equals(argument)) {
                configPath = readNextValue(iterator, argument);
            } else if ("--product".equals(argument)) {
                productId = readNextValue(iterator, argument);
            } else {
                throw new IllegalArgumentException("Неизвестный аргумент: " + argument);
            }
        }

        if (configPath == null || productId == null) {
            throw new IllegalArgumentException("Необходимо указать --config и --product");
        }

        return new CliOptions(configPath, productId);
    }

    private static String readNextValue(Iterator<String> iterator, String argument) {

        if (!iterator.hasNext()) {
            throw new IllegalArgumentException("Не указано значение для " + argument);
        }

        return iterator.next();
    }

    private static int execute(CliOptions options) throws IOException, InterruptedException {

        AppConfig config = ConfigLoader.load(Path.of(options.configPath()));

        AppConfig.ProductConfig product = findProduct(config, options.productId());

        printRequestInfo(product, config.providers());

        ProviderPollingService service = new ProviderPollingService();

        ProviderQueryResult result =
                service.fetchAll(product.id(), config.providers(), config.timeoutMs(), config.retryCount());

        printProviderStatuses(config.providers(), result);

        if (result.offers().isEmpty()) {
            System.err.println();
            System.err.println("Не удалось получить ни одного предложения.");
            return 1;
        }

        System.out.println();
        System.out.println("Полученные предложения:");

        for (Offer offer : result.offers()) {
            System.out.println(offer.providerId()
                    + " | "
                    + offer.price().format()
                    + " | доставка "
                    + offer.deliveryDays()
                    + " дн."
                    + " | наличие: "
                    + (offer.available() ? "есть" : "нет"));
        }

        Optional<Offer> bestOffer = OfferSelector.selectBest(result.offers(), config.currency());

        if (bestOffer.isEmpty()) {
            System.out.println();
            System.out.println("Нет доступных предложений в валюте " + config.currency());
            return 0;
        }

        printOffer(bestOffer.get(), product, config.currency());

        if (!result.providerErrors().isEmpty()) {
            System.out.println();
            System.out.println("Запуск завершён успешно с частичной деградацией.");
        }

        return 0;
    }

    private static AppConfig.ProductConfig findProduct(AppConfig config, String productId) {

        return config.products().stream()
                .filter(product -> product.id().equals(productId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный товар: " + productId));
    }

    private static void printRequestInfo(AppConfig.ProductConfig product, List<AppConfig.ProviderConfig> providers) {

        System.out.println("Deal Radar");
        System.out.println("Товар: " + product.id());
        System.out.println("Провайдеры: " + providers.size());
        System.out.println("Параллельный опрос партнёров...");
        System.out.println();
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

        System.out.println();
        System.out.println("Успешных ответов: " + result.offers().size());
        System.out.println("Ошибок провайдеров: " + result.providerErrors().size());
    }

    private static void printOffer(Offer offer, AppConfig.ProductConfig product, String currency) {

        System.out.println();
        System.out.println("Лучшее предложение: " + offer.providerId());
        System.out.println("Название: " + offer.title());
        System.out.println("Цена: " + offer.price().format());
        System.out.println("Доставка: " + offer.deliveryDays() + " дн.");
        System.out.println("Наличие: " + (offer.available() ? "есть" : "нет"));
        System.out.println("Ссылка: " + offer.url());

        Money targetPrice = new Money(product.targetPriceMinor(), currency);

        System.out.println("Целевая цена: " + targetPrice.format());

        if (offer.price().compareTo(targetPrice) <= 0) {
            System.out.println("Алерт: цена достигла целевой!");
        } else {
            System.out.println("Цена пока выше целевой.");
        }
    }

    private static void printWelcome() {
        System.out.println("Deal Radar — CLI-утилита поиска лучших цен.");
        System.out.println("Использование: deal-radar --config <путь> --product <id>");
    }

    private record CliOptions(String configPath, String productId) {}
}
