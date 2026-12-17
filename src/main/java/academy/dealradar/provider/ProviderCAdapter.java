package academy.dealradar.provider;

import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;

public class ProviderCAdapter implements ProviderAdapter {

    @Override
    public Offer adapt(String productId, String providerId, String json) throws IOException {
        JsonNode root = JsonSupport.parse(json);
        JsonNode item = JsonSupport.firstArrayElement(root, "offers");

        return JsonSupport.createOffer(
                productId,
                providerId,
                new JsonSupport.OfferData(
                        JsonSupport.requiredText(item, "caption"),
                        JsonSupport.requiredLong(item, "price_rub_minor"),
                        "RUB",
                        JsonSupport.requiredInt(item, "delivery_days"),
                        JsonSupport.requiredBoolean(item, "in_stock"),
                        JsonSupport.requiredText(item, "deeplink")));
    }
}
