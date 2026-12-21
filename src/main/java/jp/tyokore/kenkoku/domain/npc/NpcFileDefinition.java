package jp.tyokore.kenkoku.domain.npc;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;

public record NpcFileDefinition(Integer id, String name, Type type, String skin, int level,
                                String profession, List<Offer> offers, Option option) {
    public enum Type { TRADE, TELEPORT }

    /** Optional per-NPC settings read from the {@code option} object. */
    public record Option(Double pointRadius, Boolean distancePricing, Long baseFee, Double perBlock,
            Long rankStep) {
        /** Default search radius of a teleport NPC when the definition does not set one. */
        public static final double DEFAULT_POINT_RADIUS = 50;
        /** A radius meaning "no distance limit inside the same world and dimension". */
        public static final double UNLIMITED_POINT_RADIUS = -1;
        public static final long DEFAULT_BASE_FEE = 100;
        public static final double DEFAULT_PER_BLOCK = 0.5;
        public static final long DEFAULT_RANK_STEP = 20;
        public static final Option EMPTY = new Option(null, null, null, null, null);

        public Option {
            if (pointRadius != null && pointRadius != UNLIMITED_POINT_RADIUS && pointRadius < 0) {
                throw new IllegalArgumentException("Point radius must be -1 or non-negative");
            }
            if (baseFee != null && baseFee < 0) throw new IllegalArgumentException("Base fee must be non-negative");
            if (perBlock != null && perBlock < 0) throw new IllegalArgumentException("Per-block rate must be non-negative");
            if (rankStep != null && rankStep < 0) throw new IllegalArgumentException("Rank step must be non-negative");
        }

        public Option(Double pointRadius, Boolean distancePricing) {
            this(pointRadius, distancePricing, null, null, null);
        }

        /** The effective radius: the definition value or the default. */
        public double effectivePointRadius() {
            return pointRadius == null ? DEFAULT_POINT_RADIUS : pointRadius;
        }

        /** Whether the distance term applies; when false the rate is treated as 0. */
        public boolean effectiveDistancePricing() {
            return distancePricing == null || distancePricing;
        }

        public long effectiveBaseFee() {
            return baseFee == null ? DEFAULT_BASE_FEE : baseFee;
        }

        public double effectivePerBlock() {
            return perBlock == null ? DEFAULT_PER_BLOCK : perBlock;
        }

        public long effectiveRankStep() {
            return rankStep == null ? DEFAULT_RANK_STEP : rankStep;
        }
    }

    public NpcFileDefinition(Integer id, String name, Type type, String skin, int level,
                             String profession, List<Offer> offers) {
        this(id, name, type, skin, level, profession, offers, Option.EMPTY);
    }

    public NpcFileDefinition {
        if (option == null) option = Option.EMPTY;
        if (id != null && id <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("NPC name is required");
        Objects.requireNonNull(type);
        if (level < 1 || level > 5) throw new IllegalArgumentException("Villager level must be between 1 and 5");
        if ((skin != null && skin.isBlank()) || (profession != null && profession.isBlank())) {
            throw new IllegalArgumentException("NPC appearance values must be non-blank");
        }
        offers = List.copyOf(offers);
        if (type == Type.TELEPORT && !offers.isEmpty()) {
            throw new IllegalArgumentException("Teleport NPCs do not have fixed offers");
        }
        var ids = new HashSet<Integer>();
        var slots = new HashSet<Integer>();
        for (Offer offer : offers) {
            if (offer.tradeId() != null && !ids.add(offer.tradeId())) {
                throw new IllegalArgumentException("Duplicate trade ID " + offer.tradeId());
            }
            if (!slots.add(offer.slot())) throw new IllegalArgumentException("Duplicate trade slot " + offer.slot());
        }
    }

    public record Offer(Integer tradeId, int slot, String viewItemId, String viewName,
                        TradeFileDefinition definition) {
        public Offer {
            if (tradeId != null && tradeId <= 0) throw new IllegalArgumentException("Trade ID must be positive");
            if (slot < 0) throw new IllegalArgumentException("Trade slot cannot be negative");
            TradeTerms.requireItemKey(viewItemId);
            if (viewName != null && viewName.isBlank()) {
                throw new IllegalArgumentException("Trade view name must be non-blank");
            }
            if (definition == null && tradeId == null) {
                throw new IllegalArgumentException("A trade reference requires an ID");
            }
        }

        public Offer(Integer tradeId, int slot, String viewItemId, TradeFileDefinition definition) {
            this(tradeId, slot, viewItemId, null, definition);
        }
    }
}
