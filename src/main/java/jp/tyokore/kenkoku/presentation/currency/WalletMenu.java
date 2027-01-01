package jp.tyokore.kenkoku.presentation.currency;

import java.sql.SQLException;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.treasury.WalletAccounts;
import jp.tyokore.kenkoku.presentation.command.GameError;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

public final class WalletMenu implements Listener {
    private static final int PAGE = 45;
    private final Plugin plugin;
    private final WalletAccounts accounts;
    private final NpcDialog dialogs;

    public WalletMenu(Plugin plugin, WalletAccounts accounts, NpcDialog dialogs) {
        this.dialogs = dialogs;
        this.plugin = plugin;
        this.accounts = accounts;
    }

    private static final class View implements InventoryHolder {
        final UUID owner;
        final List<Coin> choices;
        final Inventory inventory;
        int start;
        Coin selected;

        View(Player player, List<Coin> choices) {
            this.owner = player.getUniqueId();
            this.choices = choices;
            inventory = player.getServer().createInventory(this, 54, Component.text("財布設定　通貨 → 引き出し額"));
            render();
        }

        public Inventory getInventory() { return inventory; }

        void button(int slot, Material icon, String label) {
            var item = new ItemStack(icon);
            item.editMeta(meta -> meta.displayName(Component.text(label)));
            inventory.setItem(slot, item);
        }

        void render() {
            inventory.clear();
            if (selected == null) {
                for (int i = 0; i < PAGE && i + start < choices.size(); i++) {
                    var coin = choices.get(start + i);
                    button(i, Material.GOLD_NUGGET, coin.name() + "　残高 " + coin.balance() + " " + coin.unit());
                }
                if (start > 0) button(45, Material.ARROW, "前のページ");
                if (start + PAGE < choices.size()) button(53, Material.ARROW, "次のページ");
            } else {
                for (int i = 0; i < WalletAccounts.AMOUNTS.size(); i++) {
                    button(i + 10, Material.PAPER, selected.name() + "　" + WalletAccounts.AMOUNTS.get(i)
                            + " " + selected.unit() + " に設定");
                }
                button(45, Material.ARROW, "通貨選択に戻る");
            }
            button(49, Material.BARRIER, "キャンセル");
        }
    }

    public void open(Player player) throws SQLException {
        if (dialogs != null) {
            String current;
            try {
                var saved = accounts.selected(player.getUniqueId());
                current = String.format(java.util.Locale.ROOT, "現在の設定　%s　%,d %s",
                        saved.coin().name(), saved.amount(), saved.coin().unit());
            } catch (IllegalArgumentException unavailable) {
                current = "使用する通貨を再設定してください。";
            }
            choices(player, accounts.choices(player.getUniqueId()), 0, current);
            return;
        }
        player.openInventory(new View(player, accounts.choices(player.getUniqueId())).inventory);
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof View) event.setCancelled(true);
    }

    @EventHandler
    public void click(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof View view)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !view.owner.equals(player.getUniqueId())
                || !event.isLeftClick() || event.isShiftClick()) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54 || view.inventory.getItem(slot) == null) return;
        if (slot == 49) {
            close(player, view);
        } else if (slot == 45 || slot == 53) {
            if (view.selected != null) view.selected = null;
            else view.start += slot == 45 ? -PAGE : PAGE;
            view.render();
        } else if (view.selected == null) {
            view.selected = view.choices.get(view.start + slot);
            view.render();
        } else {
            long amount = WalletAccounts.AMOUNTS.get(slot - 10);
            save(player, view.selected, amount);
            close(player, view);
        }
    }

    private void choices(Player player, List<Coin> coins, int page, String current) {
        var rows = new java.util.ArrayList<NpcDialog.Entry>();
        int total = NpcDialog.pages(coins.size(), 5);
        for (var coin : coins.stream().skip(page*5L).limit(5).toList()) {
            String label = String.format(java.util.Locale.ROOT, "%s　残高 %,d %s", coin.name(), coin.balance(), coin.unit());
            rows.add(new NpcDialog.Entry(label, () -> {
                var amounts = new java.util.ArrayList<NpcDialog.Entry>();
                for (long n : WalletAccounts.AMOUNTS) {
                    amounts.add(new NpcDialog.Entry(String.format(java.util.Locale.ROOT, "%,d %s", n, coin.unit()),
                            () -> save(player, coin, n)));
                }
                amounts.add(new NpcDialog.Entry(NpcDialog.Slot.BACK, "戻る", () -> choices(player, coins, page, current)));
                dialogs.show(player, NpcDialog.Screen.WALLET, "財布", Component.text(label + "\n引き出し額を設定"),
                        null, amounts, 2);
            }));
        }
        NpcDialog.navigation(rows, page, total, i -> choices(player, coins, i, current));
        String prompt = coins.isEmpty() ? "使用できる通貨がありません。" : "使用する通貨　" + (page+1) + " / " + total;
        dialogs.show(player, NpcDialog.Screen.WALLET, "財布", Component.text(current + "\n" + prompt), null, rows, 1);
    }

    private void save(Player player, Coin selected, long amount) {
        try {
            accounts.select(player.getUniqueId(), selected.id(), amount);
            player.sendMessage(Component.text("財布設定を保存しました。 " + selected.name()
                    + " " + amount + " " + selected.unit()));
        } catch (SQLException | IllegalArgumentException failure) {
            plugin.getLogger().log(Level.WARNING, "Wallet setting failed", failure);
            player.sendMessage(GameError.component("設定できません。現在の所属と通貨を確認してください。"));
        }
    }

    private void close(Player player, View view) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.getOpenInventory().getTopInventory().getHolder() == view) player.closeInventory();
        });
    }
}
