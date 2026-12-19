package jp.tyokore.kenkoku.domain.npc;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;

public record NpcFileDefinition(Integer id, String name, Type type, String skin, int level,
                                String profession, List<Offer> offers) {
    public enum Type { TRADE, TELEPORT }

    public NpcFileDefinition {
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
