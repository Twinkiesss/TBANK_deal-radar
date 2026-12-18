package academy.dealradar.service;

public record PriceTrend(
        int samplesCount,
        long minPriceMinor,
        long maxPriceMinor,
        long avgPriceMinor,
        long deltaFromPreviousMinor,
        long deltaFromFirstMinor) {}
