package jp.tyokore.kenkoku.application.point;

import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import org.bukkit.Location;

/**
 * Fee = NPC base + point fee + round(distance x per block) + (rank - 1) x rank step.
 * The base fee expresses the value of the NPC's location, the point fee the
 * value of the destination, and the rank term how close the destination is.
 */
public record TeleportPricing(long baseFee, double perBlock, long rankStep) {
    public static final TeleportPricing DEFAULT = new TeleportPricing(
            NpcFileDefinition.Option.DEFAULT_BASE_FEE, NpcFileDefinition.Option.DEFAULT_PER_BLOCK,
            NpcFileDefinition.Option.DEFAULT_RANK_STEP);

    public TeleportPricing {
        if (baseFee < 0 || !Double.isFinite(perBlock) || perBlock < 0 || rankStep < 0) {
            throw new IllegalArgumentException("Invalid teleport pricing");
        }
    }

    public static TeleportPricing from(NpcFileDefinition.Option option) {
        return new TeleportPricing(option.effectiveBaseFee(),
                option.effectiveDistancePricing() ? option.effectivePerBlock() : 0,
                option.effectiveRankStep());
    }

    public long fee(double distance, int rank, long pointFee) {
        if (!Double.isFinite(distance) || distance < 0) {
            throw new IllegalArgumentException("Distance must be non-negative");
        }
        if (rank < 1) throw new IllegalArgumentException("Rank must be positive");
        if (pointFee < 0) throw new IllegalArgumentException("Point fee must be non-negative");
        double raw = (double) baseFee + pointFee + distance * perBlock + (rank - 1) * (double) rankStep;
        if (raw >= Long.MAX_VALUE) return Long.MAX_VALUE;
        return Math.max(0, Math.round(raw));
    }

    /** Different worlds have no meaningful distance and use a distance of 0. */
    public long fee(Location from, Location to, int rank, long pointFee) {
        double distance = from == null || to == null || from.getWorld() == null || to.getWorld() == null
                || !from.getWorld().equals(to.getWorld()) ? 0 : from.distance(to);
        return fee(distance, rank, pointFee);
    }
}
