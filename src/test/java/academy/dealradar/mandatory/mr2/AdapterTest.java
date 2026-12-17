package academy.dealradar.mandatory.mr2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import academy.dealradar.model.Offer;
import academy.dealradar.provider.ProviderAAdapter;
import academy.dealradar.provider.ProviderBAdapter;
import academy.dealradar.provider.ProviderCAdapter;
import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MR2. Адаптеры форматов")
class AdapterTest {

    @Test
    @DisplayName("Формат провайдера A превращается в Offer")
    void adapterAProducesOffer() throws IOException {
        String json = """
                {
                  "title": "Наушники X",
                  "price": 749000,
                  "currency": "RUB",
                  "deliveryDays": 2,
                  "inStock": true,
                  "link": "https://partner-a.example/headphones-x"
                }
                """;

        Offer offer = new ProviderAAdapter().adapt("headphones-x", "provider-a", json);

        assertEquals("provider-a", offer.providerId());
        assertEquals(749000L, offer.price().amountMinor());
        assertEquals("RUB", offer.price().currency());
        assertEquals(2, offer.deliveryDays());
        assertTrue(offer.available());
    }

    @Test
    @DisplayName("Формат провайдера B превращается в Offer")
    void adapterBProducesOffer() throws IOException {
        String json = """
                {
                  "items": [
                    {
                      "name": "Наушники X",
                      "cost": {
                        "amount": 739000,
                        "currencyCode": "RUB"
                      },
                      "shipping": {
                        "days": 5
                      },
                      "available": true,
                      "url": "https://partner-b.example/headphones-x"
                    }
                  ]
                }
                """;

        Offer offer = new ProviderBAdapter().adapt("headphones-x", "provider-b", json);

        assertEquals("provider-b", offer.providerId());
        assertEquals(739000L, offer.price().amountMinor());
        assertEquals("RUB", offer.price().currency());
        assertEquals(5, offer.deliveryDays());
        assertTrue(offer.available());
    }

    @Test
    @DisplayName("Формат провайдера C превращается в Offer")
    void adapterCProducesOffer() throws IOException {
        String json = """
                {
                  "offers": [
                    {
                      "caption": "Наушники X",
                      "price_rub_minor": 739000,
                      "in_stock": true,
                      "delivery_days": 3,
                      "deeplink": "https://partner-c.example/headphones-x"
                    }
                  ]
                }
                """;

        Offer offer = new ProviderCAdapter().adapt("headphones-x", "provider-c", json);

        assertEquals("provider-c", offer.providerId());
        assertEquals(739000L, offer.price().amountMinor());
        assertEquals("RUB", offer.price().currency());
        assertEquals(3, offer.deliveryDays());
        assertTrue(offer.available());
    }

    @Test
    @DisplayName("Битый JSON от провайдера не роняет программу")
    void invalidJsonDoesNotCrash() {
        assertThrows(
                IOException.class, () -> new ProviderAAdapter().adapt("headphones-x", "provider-a", "{invalid json"));
    }
}
