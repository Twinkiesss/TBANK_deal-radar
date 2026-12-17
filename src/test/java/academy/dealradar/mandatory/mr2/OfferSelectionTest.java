package academy.dealradar.mandatory.mr2;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import academy.dealradar.model.Money;
import academy.dealradar.model.Offer;
import academy.dealradar.service.OfferSelector;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MR2. Выбор лучшего предложения")
class OfferSelectionTest {

    private Offer offer(String provider, long price, int delivery, boolean available) {

        return new Offer(
                "headphones-x",
                provider,
                "Наушники X",
                new Money(price, "RUB"),
                URI.create("https://" + provider + ".example/product"),
                available,
                delivery);
    }

    @Test
    @DisplayName("Выбирается минимальная цена")
    void cheapestOfferWins() {
        Offer a = offer("provider-a", 749000, 2, true);
        Offer b = offer("provider-b", 739000, 5, true);

        Offer best = OfferSelector.selectBest(List.of(a, b), "RUB").orElseThrow();

        assertEquals("provider-b", best.providerId());
    }

    @Test
    @DisplayName("При равной цене выигрывает меньший срок доставки")
    void deliveryBreaksPriceTie() {
        Offer a = offer("provider-a", 739000, 5, true);
        Offer b = offer("provider-b", 739000, 2, true);

        Offer best = OfferSelector.selectBest(List.of(a, b), "RUB").orElseThrow();

        assertEquals("provider-b", best.providerId());
    }

    @Test
    @DisplayName("При полном равенстве выигрывает лексикографически меньший providerId")
    void providerIdBreaksFullTie() {
        Offer a = offer("provider-b", 739000, 2, true);
        Offer b = offer("provider-a", 739000, 2, true);

        Offer best = OfferSelector.selectBest(List.of(a, b), "RUB").orElseThrow();

        assertEquals("provider-a", best.providerId());
    }

    @Test
    @DisplayName("Недоступные офферы не участвуют в выборе")
    void unavailableOffersAreIgnored() {
        Offer unavailable = offer("provider-a", 100000, 1, false);
        Offer available = offer("provider-b", 739000, 5, true);

        Offer best =
                OfferSelector.selectBest(List.of(unavailable, available), "RUB").orElseThrow();

        assertEquals("provider-b", best.providerId());

        assertTrue(best.available());
    }
}
