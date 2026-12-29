package jp.tyokore.kenkoku.application.trade;

import java.util.Objects;
import java.util.UUID;
import org.bukkit.entity.Player;

public record TradeRequest(Player player, UUID npcEntityId, int npcDefinitionId, int tradeId) {
    public TradeRequest {
        Objects.requireNonNull(player);
        Objects.requireNonNull(npcEntityId);
        if (npcDefinitionId <= 0 || tradeId <= 0) throw new IllegalArgumentException("Invalid trade request ID");
    }
}
