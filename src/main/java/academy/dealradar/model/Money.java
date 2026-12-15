package academy.dealradar.model;

import java.util.Locale;
import java.util.Objects;

public record Money(long amountMinor, String currency) implements Comparable<Money> {

    private static final long MINOR_UNITS_PER_MAJOR = 100;

    public Money {
        if (amountMinor < 0) {
            throw new IllegalArgumentException("Цена не может быть отрицательной");
        }
        if (currency == null || currency.isBlank()) {
            throw new IllegalArgumentException("Валюта не задана");
        }

        currency = currency.trim().toUpperCase(Locale.ROOT);
    }

    @Override
    public int compareTo(Money other) {
        Objects.requireNonNull(other, "other");

        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException("Нельзя сравнивать разные валюты");
        }

        return Long.compare(amountMinor, other.amountMinor);
    }

    public String format() {
        long major = amountMinor / MINOR_UNITS_PER_MAJOR;
        long minor = amountMinor % MINOR_UNITS_PER_MAJOR;

        return "%d.%02d %s".formatted(major, minor, currency);
    }

    @Override
    public String toString() {
        return format();
    }
}
