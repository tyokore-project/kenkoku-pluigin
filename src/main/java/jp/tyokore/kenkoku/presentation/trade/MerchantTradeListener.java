package jp.tyokore.kenkoku.presentation.trade;

import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import org.bukkit.Bukkit;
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
    private record Operation(UUID player, UUID npc, int tradeId) {}

    private final Map<Merchant, MerchantView> views = new HashMap<>();
    private final Consumer<TradeRequest> handler;

    private final IntSupplier currentTick;
    private final Set<Operation> handled = new HashSet<>();
    private int lastTick;

    public MerchantTradeListener(Consumer<TradeRequest> handler) {
        this(handler, Bukkit::getCurrentTick);
    }

    MerchantTradeListener(Consumer<TradeRequest> handler, IntSupplier currentTick) {
        this.handler = Objects.requireNonNull(handler);
        this.currentTick = Objects.requireNonNull(currentTick);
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
        if (meta == null) return;
        var data = meta.getPersistentDataContainer();
        if (!tradeId.equals(data.get(MerchantView.DISPLAY_KEY, PersistentDataType.INTEGER))
                || !view.viewId().equals(data.get(MerchantView.VIEW_KEY, PersistentDataType.STRING))) return;

        // Paper can report overlapping result actions in the same tick.
        int tick = currentTick.getAsInt();
        if (tick != lastTick) {
            handled.clear();
            lastTick = tick;
        }
        UUID npcUuid = npc.getUniqueId();
        if (!handled.add(new Operation(player.getUniqueId(), npcUuid, tradeId))) return;
        handler.accept(new TradeRequest(player, npcUuid, npcId, tradeId));
    }
}
