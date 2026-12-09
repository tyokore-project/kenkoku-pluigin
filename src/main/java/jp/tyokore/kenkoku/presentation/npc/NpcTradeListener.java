package jp.tyokore.kenkoku.presentation.npc;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import jp.tyokore.kenkoku.presentation.trade.MerchantTradeListener;
import jp.tyokore.kenkoku.presentation.trade.MerchantView;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;

/** Opens the stored trade list on a trade NPC, replacing the vanilla villager trades. */
public final class NpcTradeListener implements Listener {
    private final NpcDefinitionRepository definitions;
    private final OriginalItemRepository items;
    private final OriginalItemFactory factory;
    private final MerchantTradeListener trades;
    private final Supplier<ItemStack> tickets;

    public NpcTradeListener(NpcDefinitionRepository definitions, OriginalItemRepository items,
            OriginalItemFactory factory, MerchantTradeListener trades, Supplier<ItemStack> tickets) {
        this.definitions = definitions;
        this.items = items;
        this.factory = factory;
        this.trades = trades;
        this.tickets = tickets;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager npc)) return;
        Integer id = NpcSpawner.definitionId(npc);
        if (id == null) return;
        NpcFileDefinition stored;
        try {
            stored = definitions.npc(id).orElse(null);
        } catch (SQLException e) {
            return;
        }
        if (stored == null || stored.type() != NpcFileDefinition.Type.TRADE) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        var offers = offers(stored, this::display);
        if (offers.isEmpty()) {
            player.sendMessage("§c表示できる取引がありません。");
            return;
        }
        ensureTicket(player);
        trades.register(new MerchantView(npc, offers, tickets.get()));
        player.openMerchant(npc, true);
    }

    private void ensureTicket(Player player) {
        if (hasTicket(player.getInventory().getContents())) return;
        ItemDelivery.give(player, tickets.get());
        player.sendMessage("§e取引チケットを渡しました。取引画面のスロットに置いてください。");
    }

    /** True when the contents already hold a trade ticket, so it is given only once. */
    static boolean hasTicket(ItemStack[] contents) {
        for (ItemStack item : contents) {
            if (item != null && TradeTicket.IDENTIFIER.equals(ItemIdentity.get(item))) return true;
        }
        return false;
    }

    /** The display list of one NPC, skipping entries whose display item cannot be built. */
    static List<MerchantView.Offer> offers(NpcFileDefinition npc, Function<String, ItemStack> display) {
        var offers = new ArrayList<MerchantView.Offer>();
        int order = 0;
        for (var offer : npc.offers()) {
            ItemStack item = display.apply(offer.viewItemId());
            if (item == null) continue;
            offers.add(new MerchantView.Offer(offer.tradeId(), order++, item));
        }
        return offers;
    }

    private ItemStack display(String key) {
        Material material = Material.matchMaterial(key);
        if (material != null) return new ItemStack(material);
        try {
            return items.find(key).map(factory::create).orElse(null);
        } catch (SQLException e) {
            return null;
        }
    }
}
