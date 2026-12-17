package academy.dealradar.provider;

import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;

public class ProviderBAdapter implements ProviderAdapter {

    @Override
    public Offer adapt(String productId, String providerId, String json) throws IOException {
        JsonNode root = JsonSupport.parse(json);
        JsonNode item = JsonSupport.firstArrayElement(root, "items");
        JsonNode cost = JsonSupport.requiredObject(item, "cost");
        JsonNode shipping = JsonSupport.requiredObject(item, "shipping");

        return JsonSupport.createOffer(
                productId,
                providerId,
                new JsonSupport.OfferData(
                        JsonSupport.requiredText(item, "name"),
                        JsonSupport.requiredLong(cost, "amount"),
                        JsonSupport.requiredText(cost, "currencyCode"),
                        JsonSupport.requiredInt(shipping, "days"),
                        JsonSupport.requiredBoolean(item, "available"),
                        JsonSupport.requiredText(item, "url")));
    }
}
