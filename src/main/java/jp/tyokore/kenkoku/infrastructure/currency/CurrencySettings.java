package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.domain.currency.AmountValidator;

import org.bukkit.configuration.ConfigurationSection;

public record CurrencySettings(String name, String unit) {
    public CurrencySettings {
        if (name == null || name.isBlank() || unit == null || unit.isBlank()) {
            throw new IllegalArgumentException("currency.name and currency.unit must be non-empty strings");
        }
    }

    public static CurrencySettings from(ConfigurationSection config) {
        return new CurrencySettings(config.getString("currency.name"), config.getString("currency.unit"));
    }

    public String display(long amount) {
        return AmountValidator.requireNonNegative(amount) + " " + unit;
    }
}
