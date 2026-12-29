package jp.tyokore.kenkoku.presentation.trade.event;

import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Synchronous notification after an accepted trade attempt has returned or failed. */
public final class KenkokuTradeEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final TradeRequest request;
    private final TradeService.Result result;

    public KenkokuTradeEvent(TradeRequest request, TradeService.Result result) {
        this.request = Objects.requireNonNull(request);
        this.result = Objects.requireNonNull(result);
    }

    public Player getPlayer() { return request.player(); }
    public UUID getNpcEntityId() { return request.npcEntityId(); }
    public int getNpcDefinitionId() { return request.npcDefinitionId(); }
    public int getTradeId() { return request.tradeId(); }
    public TradeService.Result getResult() { return result; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
