package academy.dealradar.provider;

import academy.dealradar.model.Offer;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;

public class ProviderAAdapter implements ProviderAdapter {

    @Override
    public Offer adapt(String productId, String providerId, String json) throws IOException {
        JsonNode root = JsonSupport.parse(json);

        return JsonSupport.createOffer(
                productId,
                providerId,
                new JsonSupport.OfferData(
                        JsonSupport.requiredText(root, "title"),
                        JsonSupport.requiredLong(root, "price"),
                        JsonSupport.requiredText(root, "currency"),
                        JsonSupport.requiredInt(root, "deliveryDays"),
                        JsonSupport.requiredBoolean(root, "inStock"),
                        JsonSupport.requiredText(root, "link")));
    }
}
