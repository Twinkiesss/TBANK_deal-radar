package academy.dealradar.provider;

import academy.dealradar.model.Offer;
import java.io.IOException;

public interface ProviderAdapter {
    Offer adapt(String productId, String providerId, String json) throws IOException;
}
