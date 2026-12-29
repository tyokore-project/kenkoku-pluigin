package jp.tyokore.kenkoku.presentation.territory;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import java.sql.SQLException;
import java.util.UUID;
import java.util.HashMap;
import jp.tyokore.kenkoku.infrastructure.territory.Territories;
import jp.tyokore.kenkoku.infrastructure.territory.Territories.Plot;
import jp.tyokore.kenkoku.presentation.command.GameError;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class TerritoryMenu implements Listener {

    private static final String TERRITORY_CLAIM_IDENTIFIER = "territory_claim";

    private final JavaPlugin plugin;
    private final Territories lands;
    private final long price;
    record Choice(Inventory menu, int country, Plot plot, boolean release) {}
    private final HashMap<UUID, Choice> choices = new HashMap<>();

    public TerritoryMenu(JavaPlugin plugin, Territories lands, long price) {
        this.plugin = plugin;
        this.lands = lands;
        this.price = price;
    }


    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                && event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null || !TERRITORY_CLAIM_IDENTIFIER.equals(ItemIdentity.get(item))) return;

        event.setCancelled(true);

        var actor = player.getUniqueId();
        try {
            var plot = TerritoryGuard.plotAt(player.getLocation());
            var kingdom = lands.kingdom(actor);
            var owner = lands.owner(plot);
            if (owner.isPresent() && owner.get().id() != kingdom.id()) {
                player.sendMessage(GameError.format("他国の領土です。"));
                return;
            }
            var menu = plugin.getServer().createInventory(null, 9,
                    Component.text(kingdom.name() + " 領土管理 [" + plot.x() + ", " + plot.z() + "]"));
            menu.setItem(2, owner.isPresent() ? GuestMenu.button(Material.RED_WOOL, "放棄する（返金なし）")
                    : GuestMenu.button(Material.LIME_WOOL, "国庫から " + price + " G で取得"));
            menu.setItem(6, GuestMenu.button(Material.BARRIER, "キャンセル"));
            if (player.openInventory(menu) != null) choices.put(actor, new Choice(menu, kingdom.id(), plot, owner.isPresent()));
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.format(e.getMessage()));
        } catch (SQLException e) {
            failure(player, e);
        }
    }

    private void failure(Player player, SQLException e) {
        plugin.getLogger().log(java.util.logging.Level.SEVERE, "Territory operation failed", e);
        player.sendMessage(GameError.format("処理結果を確認できません。再操作せず運営に連絡してください。"));
    }

    @EventHandler
    public void close(org.bukkit.event.inventory.InventoryCloseEvent event) {
        var id = event.getPlayer().getUniqueId();
        var choice = choices.get(id);
        if (choice != null && choice.menu().equals(event.getInventory())) choices.remove(id);
    }

    @EventHandler
    public void drag(org.bukkit.event.inventory.InventoryDragEvent event) {
        var choice = choices.get(event.getWhoClicked().getUniqueId());
        if (choice != null && choice.menu().equals(event.getInventory())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        var actor = player.getUniqueId();
        var choice = choices.get(actor);
        if (choice == null || !choice.menu().equals(event.getInventory())) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot != 2 && slot != 6) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (choices.get(actor) != choice || !player.getOpenInventory().getTopInventory().equals(choice.menu())) return;
            choices.remove(actor);
            player.closeInventory();
            if (slot == 2) confirm(player, choice);
        });
    }

    void confirm(Player player, Choice choice) {
        if (!player.isOnline() || !choice.plot().equals(TerritoryGuard.plotAt(player.getLocation()))
                || !TERRITORY_CLAIM_IDENTIFIER.equals(ItemIdentity.get(player.getInventory().getItemInMainHand()))) {
            player.sendMessage(GameError.format("場所または持ち物が変わりました。操作をキャンセルしました。"));
            return;
        }
        try {
            if (choice.release()) {
                lands.release(player.getUniqueId(), choice.country(), choice.plot());
                player.sendMessage("領土を放棄しました。返金はありません。");
            } else {
                long balance = lands.claim(player.getUniqueId(), choice.country(), choice.plot(), price);
                player.sendMessage("領土を取得しました。国庫残高 " + balance + " G");
            }
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.format(e.getMessage()));
        } catch (SQLException e) {
            failure(player, e);
        }
    }
}
