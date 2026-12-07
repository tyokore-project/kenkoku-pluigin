package jp.tyokore.kenkoku.presentation.trade;

import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.persistence.PersistentDataType;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;

public final class MerchantTradeListener implements Listener {
    private final Map<Merchant, MerchantView> views = new HashMap<>();
    private final Consumer<TradeRequest> handler;

    public MerchantTradeListener(Consumer<TradeRequest> handler) {
        this.handler = Objects.requireNonNull(handler);
    }

    public void register(MerchantView view) {
        views.put(view.merchant(), view);
    }

    public void unregister(Merchant merchant) {
        views.remove(merchant);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        if (event.isCancelled()) return;
        var npc = event.getMerchant();
        Integer npcId = NpcSpawner.definitionId(npc);
        if (npcId == null) return;
        // The vanilla result is a display item; only the handler may grant rewards.
        event.setCancelled(true);
        MerchantView view = views.get(npc);
        if (view == null) return;
        var player = event.getPlayer();
        if (!(player.getOpenInventory().getTopInventory() instanceof MerchantInventory inventory)
                || !npc.equals(inventory.getMerchant())) return;
        Integer tradeId = view.tradeId(inventory.getSelectedRecipeIndex());
        if (tradeId == null || !TradeTicket.IDENTIFIER.equals(ItemIdentity.get(inventory.getItem(0)))) return;
        var result = event.getTrade().getResult();
        var meta = result.getItemMeta();
        if (meta == null || !tradeId.equals(meta.getPersistentDataContainer().get(MerchantView.DISPLAY_KEY, PersistentDataType.INTEGER))) return;
        handler.accept(new TradeRequest(player, npc.getUniqueId(), npcId, tradeId));
    }
}
