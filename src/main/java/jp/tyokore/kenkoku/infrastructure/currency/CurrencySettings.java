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

    /** The one balance line shown in the action bar, shared by the wallet and banknote displays. */
    public String balance(long amount) {
        return "所持金: " + display(amount);
    }
}
