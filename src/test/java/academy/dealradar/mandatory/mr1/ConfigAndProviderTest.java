package academy.dealradar.mandatory.mr1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import academy.dealradar.config.AppConfig;
import academy.dealradar.mock.MockPartnerServer;
import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import academy.dealradar.provider.ProviderAClient;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MR1. Конфиг и один провайдер")
class ConfigAndProviderTest {

    @Test
    @DisplayName("Пустой список товаров или провайдеров отклоняется")
    void emptyProductsOrProvidersAreRejected() {
        AppConfig.ProviderConfig provider =
                new AppConfig.ProviderConfig("provider-a", "http://localhost:8085/provider-a/offers");

        AppConfig.ProductConfig product = new AppConfig.ProductConfig("headphones-x", 700000);

        assertThrows(
                IllegalArgumentException.class,
                () -> new AppConfig(2000, 2, "RUB", java.util.List.of(provider), java.util.List.of()));

        assertThrows(
                IllegalArgumentException.class,
                () -> new AppConfig(2000, 2, "RUB", java.util.List.of(), java.util.List.of(product)));
    }

    @Test
    @DisplayName("timeoutMs <= 0 и retryCount < 0 отклоняются")
    void invalidTimeoutOrRetryIsRejected() {
        AppConfig.ProviderConfig provider =
                new AppConfig.ProviderConfig("provider-a", "http://localhost:8085/provider-a/offers");

        AppConfig.ProductConfig product = new AppConfig.ProductConfig("headphones-x", 700000);

        assertThrows(
                IllegalArgumentException.class,
                () -> new AppConfig(0, 2, "RUB", java.util.List.of(provider), java.util.List.of(product)));

        assertThrows(
                IllegalArgumentException.class,
                () -> new AppConfig(2000, -1, "RUB", java.util.List.of(provider), java.util.List.of(product)));
    }

    @Test
    @DisplayName("Отрицательная цена и пустая валюта отклоняются")
    void invalidMoneyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Money(-100, "RUB"));

        assertThrows(IllegalArgumentException.class, () -> new Money(100, ""));

        assertThrows(IllegalArgumentException.class, () -> new Money(100, " "));
    }

    @Test
    @DisplayName("Запрос к одному провайдеру выполняется, ответ превращается в Offer")
    void singleProviderResponseBecomesOffer() throws IOException, InterruptedException {
        HttpServer server = MockPartnerServer.start(0);

        try {
            int port = server.getAddress().getPort();

            ProviderAClient client = new ProviderAClient("http://localhost:" + port + "/provider-a/offers", 3000);

            Offer offer = client.fetch("headphones-x");

            assertEquals("headphones-x", offer.productId());
            assertEquals("provider-a", offer.providerId());
            assertEquals(749000L, offer.price().amountMinor());
            assertEquals("RUB", offer.price().currency());
            assertEquals(2, offer.deliveryDays());
            assertTrue(offer.available());
            assertTrue(offer.title().contains("Наушники"));
            assertEquals("https://partner-a.example/headphones-x", offer.url().toString());
            assertFalse(offer.title().isBlank());
        } finally {
            server.stop(0);
        }
    }
}
