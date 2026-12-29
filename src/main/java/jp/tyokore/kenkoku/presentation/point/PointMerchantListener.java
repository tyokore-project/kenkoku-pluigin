package jp.tyokore.kenkoku.presentation.point;

import io.papermc.paper.event.player.PlayerTradeEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.ObjIntConsumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantInventory;
import org.bukkit.persistence.PersistentDataType;

/** Turns a selection in the point merchant screen into one teleport call. */
public final class PointMerchantListener implements Listener {
    private record Operation(UUID player, int pointId) {}

    private final Map<Merchant, PointMerchantView> views = new HashMap<>();
    private final ObjIntConsumer<Player> handler;
    private final IntSupplier currentTick;
    private final Set<Operation> handled = new HashSet<>();
    private int lastTick;

    public PointMerchantListener(ObjIntConsumer<Player> handler) {
        this(handler, Bukkit::getCurrentTick);
    }

    PointMerchantListener(ObjIntConsumer<Player> handler, IntSupplier currentTick) {
        this.handler = Objects.requireNonNull(handler);
        this.currentTick = Objects.requireNonNull(currentTick);
    }

    public void register(PointMerchantView view) {
        views.put(view.merchant(), view);
    }

    /**
     * Closes the point merchant screens of the given players, e.g. after a
     * point changed. They reopen the NPC to see the new list.
     */
    public void closeViews(Iterable<? extends Player> players) {
        for (Player player : players) {
            if (player.getOpenInventory().getTopInventory() instanceof MerchantInventory inventory
                    && views.containsKey(inventory.getMerchant())) {
                player.closeInventory();
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent event) {
        if (event.isCancelled()) return;
        Merchant merchant = event.getMerchant();
        PointMerchantView view = views.get(merchant);
        if (view == null) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (!(player.getOpenInventory().getTopInventory() instanceof MerchantInventory inventory)
                || !merchant.equals(inventory.getMerchant())) return;
        Integer pointId = view.pointId(inventory.getSelectedRecipeIndex());
        if (pointId == null || !TradeTicket.IDENTIFIER.equals(ItemIdentity.get(inventory.getItem(0)))) return;
        var result = event.getTrade().getResult();
        var meta = result.getItemMeta();
        if (meta == null) return;
        var data = meta.getPersistentDataContainer();
        if (!pointId.equals(data.get(PointMerchantView.DISPLAY_KEY, PersistentDataType.INTEGER))
                || !view.viewId().equals(data.get(PointMerchantView.VIEW_KEY, PersistentDataType.STRING))) return;

        // Paper can report overlapping result actions in the same tick.
        int tick = currentTick.getAsInt();
        if (tick != lastTick) {
            handled.clear();
            lastTick = tick;
        }
        if (!handled.add(new Operation(player.getUniqueId(), pointId))) return;
        handler.accept(player, pointId);
    }
}
