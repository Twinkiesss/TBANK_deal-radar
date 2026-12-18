package academy.dealradar.provider;

import academy.dealradar.model.Offer;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class ProviderResilienceSupport {

    private final long minIntervalMillis;
    private final long cacheTtlMillis;
    private final Map<String, Long> lastRequestAtMillis = new ConcurrentHashMap<>();
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public ProviderResilienceSupport(long minIntervalMillis, long cacheTtlMillis) {
        this.minIntervalMillis = Math.max(0L, minIntervalMillis);
        this.cacheTtlMillis = Math.max(0L, cacheTtlMillis);
    }

    public static ProviderResilienceSupport disabled() {
        return new ProviderResilienceSupport(0L, 0L);
    }

    public Optional<Offer> getCached(String providerId, String productId) {
        if (cacheTtlMillis <= 0L) {
            return Optional.empty();
        }
        String key = providerId + ":" + productId;
        CacheEntry entry = cache.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (Instant.now().toEpochMilli() - entry.storedAtMillis() > cacheTtlMillis) {
            cache.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.offer());
    }

    public void putCached(String providerId, String productId, Offer offer) {
        if (cacheTtlMillis <= 0L) {
            return;
        }
        cache.put(
                providerId + ":" + productId,
                new CacheEntry(offer, Instant.now().toEpochMilli()));
    }

    public void acquirePermit(String providerId) throws InterruptedException {
        if (minIntervalMillis <= 0L) {
            return;
        }
        synchronized (providerId.intern()) {
            long now = System.currentTimeMillis();
            Long last = lastRequestAtMillis.get(providerId);
            if (last != null) {
                long waitMs = minIntervalMillis - (now - last);
                if (waitMs > 0L) {
                    Thread.sleep(waitMs);
                }
            }
            lastRequestAtMillis.put(providerId, System.currentTimeMillis());
        }
    }

    private record CacheEntry(Offer offer, long storedAtMillis) {}
}
