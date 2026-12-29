package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import jp.tyokore.kenkoku.presentation.point.PointListCommand;
import jp.tyokore.kenkoku.presentation.point.PointMerchantListener;
import jp.tyokore.kenkoku.presentation.point.TeleportContext;
import jp.tyokore.kenkoku.presentation.point.PointMerchantView;
import jp.tyokore.kenkoku.presentation.point.PointSelection;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Opens the nearby point list for a teleport-type NPC. The configured GUI type
 * decides whether it is the vanilla merchant screen, a Skript chest menu, or
 * the plugin's own dialog. Trade NPCs are left to their own view.
 */
public final class TeleportNpcListener implements Listener {
    private static final String UNAVAILABLE = "ポイント一覧は現在利用できません。";

    private final NpcDefinitionRepository definitions;
    private final NpcGuiSettings settings;
    private final PointListService points;
    private final PointMerchantListener merchants;
    private final PointSelection selection;
    private final NpcDialog.Presenter dialogs;
    private final Supplier<ItemStack> tickets;

    public TeleportNpcListener(NpcDefinitionRepository definitions, NpcGuiSettings settings,
            PointListService points, PointMerchantListener merchants, PointSelection selection,
            NpcDialog.Presenter dialogs, Supplier<ItemStack> tickets) {
        this.definitions = definitions;
        this.settings = settings;
        this.points = points;
        this.merchants = merchants;
        this.selection = selection;
        this.dialogs = dialogs;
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
        if (stored == null || stored.type() != NpcFileDefinition.Type.TELEPORT) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        switch (settings.type()) {
            case SKRIPT -> {
                TeleportContext.set(player.getUniqueId(), new TeleportContext.Context(id, stored.option()));
                command(player, settings.teleportCommand());
            }
            case NORMAL -> openMerchant(player, npc, stored);
            case ORIGINAL -> openDialog(player, stored);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        TeleportContext.take(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        points.forget(event.getPlayer().getUniqueId());
        TeleportContext.take(event.getPlayer().getUniqueId());
    }

    private static void command(Player player, String command) {
        if (command == null || command.isBlank()) {
            player.sendMessage(GameError.format(UNAVAILABLE));
        } else {
            player.performCommand(command);
        }
        // Skript opens its GUI synchronously. When nothing opened, the top inventory is the player's
        // own crafting grid (held by the player), so drop the context instead of leaking it into a
        // later /kenkoku-points that would inherit this NPC's radius and fee.
        if (player.getOpenInventory().getTopInventory().getHolder() == player) {
            TeleportContext.take(player.getUniqueId());
        }
    }

    private void openMerchant(Player player, Villager npc, NpcFileDefinition stored) {
        List<PointListService.Entry> entries = nearby(player, stored);
        if (entries == null) return;
        if (entries.isEmpty()) {
            player.sendMessage("§e近くにポイントはありません");
            return;
        }
        var offers = new ArrayList<PointMerchantView.Offer>();
        for (int order = 0; order < entries.size(); order++) {
            var entry = entries.get(order);
            offers.add(new PointMerchantView.Offer(entry.id(), order, display(entry)));
        }
        ensureTicket(player);
        merchants.register(new PointMerchantView(npc, offers, tickets.get()));
        player.openMerchant(npc, true);
    }

    /** The merchant screen needs a ticket in the input slot; hand out one if the player has none. */
    private void ensureTicket(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (TradeTicket.isTicket(item)) return;
        }
        ItemDelivery.give(player, tickets.get());
    }

    private void openDialog(Player player, NpcFileDefinition stored) {
        List<PointListService.Entry> entries = nearby(player, stored);
        if (entries == null) return;
        if (entries.isEmpty()) {
            player.sendMessage("§e近くにポイントはありません");
            return;
        }
        dialogs.show(player, Component.text("テレポート先"), entries.stream()
                .map(entry -> new NpcDialog.Entry(
                        Component.text(entry.name()),
                        Component.text(coordinates(entry) + " / " + entry.fee()),
                        () -> selection.select(player, entry.id())))
                .toList());
    }

    private List<PointListService.Entry> nearby(Player player, NpcFileDefinition stored) {
        var option = stored == null ? NpcFileDefinition.Option.EMPTY : stored.option();
        try {
            return points.list(player, option.effectivePointRadius(), option);
        } catch (SQLException e) {
            player.sendMessage(GameError.format("ポイントの取得に失敗しました。"));
            return null;
        }
    }

    private static String coordinates(PointListService.Entry entry) {
        return (int) entry.x() + ", " + (int) entry.y() + ", " + (int) entry.z();
    }

    private static ItemStack display(PointListService.Entry entry) {
        var item = new ItemStack(Material.ENDER_PEARL);
        var meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(entry.name()));
            meta.lore(List.of(
                    Component.text("座標: " + coordinates(entry)),
                    Component.text("料金: " + entry.fee())));
            item.setItemMeta(meta);
        }
        return item;
    }
}
