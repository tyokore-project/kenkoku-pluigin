package jp.tyokore.kenkoku.application.point;

import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Computes a teleport fee from the distance: base plus a per-block rate,
 * clamped to the configured bounds. A per-block rate of 0 keeps the old flat
 * fee. Different worlds have no meaningful distance, so they use the base.
 */
public record TeleportPricing(long base, long perBlock, long minimum, long maximum) {
    public static final long DEFAULT_MAXIMUM = 1_000_000;

    public TeleportPricing {
        if (base < 0 || perBlock < 0 || minimum < 0 || maximum < minimum) {
            throw new IllegalArgumentException("Invalid teleport pricing");
        }
    }

    public static TeleportPricing from(ConfigurationSection config) {
        Objects.requireNonNull(config);
        return new TeleportPricing(
                config.getLong("teleport.pricing.base", TeleportService.DEFAULT_FEE),
                config.getLong("teleport.pricing.per-block", 0),
                config.getLong("teleport.pricing.minimum", 0),
                config.getLong("teleport.pricing.maximum", DEFAULT_MAXIMUM));
    }

    public long fee(Location from, Location to) {
        if (from == null || to == null || from.getWorld() == null || to.getWorld() == null
                || !from.getWorld().equals(to.getWorld())) {
            return clamp(base);
        }
        return clamp(base + Math.round(from.distance(to) * perBlock));
    }

    private long clamp(long fee) {
        return Math.max(minimum, Math.min(maximum, fee));
    }
}
