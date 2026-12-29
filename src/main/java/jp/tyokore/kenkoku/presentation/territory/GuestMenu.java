package jp.tyokore.kenkoku.presentation.territory;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore.UncertainTransactionException;
import jp.tyokore.kenkoku.infrastructure.territory.GuestRepository;
import jp.tyokore.kenkoku.infrastructure.territory.GuestRepository.Invite;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.TabExecutor;
import java.util.List;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.presentation.command.ScopeNames;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository.Target;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public final class GuestMenu implements Listener, TabExecutor {
    private record Request(Player sender, Invite invite, Inventory menu, Runnable openCountry) {}
    private final Map<UUID, Request> requests = new HashMap<>();
    private final JavaPlugin plugin;
    private final GuestRepository guests;
    private final NationalityRepository nationals;

    public GuestMenu(JavaPlugin plugin, GuestRepository guests, NationalityRepository nationals) {
        this.plugin = plugin;
        this.guests = guests;
        this.nationals = nationals;
    }

    static ItemStack button(Material type, String name) {
        var item = new ItemStack(type);
        item.editMeta(meta -> meta.displayName(Component.text(name)));
        return item;
    }

    private void failure(CommandSender player, SQLException error) {
        plugin.getLogger().log(Level.SEVERE, "Guest operation failed", error);
        player.sendMessage(GameError.format("処理結果を確認できません。再操作せず運営に連絡してください。"));
    }

    @EventHandler(ignoreCancelled = true)
    public void invite(PlayerInteractEntityEvent event) {
        Player sender = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Player guest)
                || !"guest_invitation".equals(ItemIdentity.get(sender.getInventory().getItemInMainHand()))) return;
        event.setCancelled(true);
        try {
            int country = nationals.countryOf(sender.getUniqueId()).orElseThrow(
                    () -> new IllegalArgumentException("国民だけが招待できます。"));
            if (pending(guest) != null) throw new IllegalArgumentException("相手は招待に回答中です。");
            String name = guests.countryName(country);
            var menu = plugin.getServer().createInventory(null, 9, Component.text(name + " のゲスト招待"));
            menu.setItem(2, button(Material.LIME_WOOL, "承認（建築・破壊を24時間許可）"));
            menu.setItem(6, button(Material.RED_WOOL, "拒否"));
            var invite = guests.invite(country, guest.getUniqueId(), sender.getUniqueId());
            var request = new Request(sender, invite, menu, null);
            requests.put(guest.getUniqueId(), request);
            guest.sendMessage(sender.getName() + " さんから " + name + " のゲスト招待です。");
            guest.sendMessage("見逃した場合は「招待状」を右クリックまたはタップして再表示できます。");
            if (canPrompt(guest)) guest.openInventory(menu);
            sender.sendMessage("取り消しは /kguest revoke " + ScopeNames.labels(List.of(new Target(String.valueOf(country), name, true))).getFirst().name() + " " + guest.getName());
        } catch (IllegalArgumentException e) {
            sender.sendMessage(GameError.format(e.getMessage()));
        } catch (SQLException e) {
            failure(sender, e);
        }
    }

    static boolean canPrompt(Player guest) {
        return guest.getOpenInventory().getType() == InventoryType.CRAFTING;
    }

    private void cancel(Request request) {
        requests.remove(request.invite().guest(), request);
        try {
            guests.cancel(request.invite());
        } catch (SQLException e) {
            failure(request.sender(), e);
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        for (var r : java.util.List.copyOf(requests.values())) {
            if (r.sender() == event.getPlayer() || r.invite().guest().equals(event.getPlayer().getUniqueId())) {
                var guest = plugin.getServer().getPlayer(r.invite().guest());
                if (guest != null && guest != event.getPlayer()) {
                    guest.sendMessage(GameError.format("招待者が退出しました。再招待が必要です。"));
                    if (guest.getOpenInventory().getTopInventory().equals(r.menu())) guest.closeInventory();
                }
                cancel(r);
            }
        }
    }

    private Request pending(Player guest) throws SQLException {
        var r = requests.get(guest.getUniqueId());
        if (r == null || guests.isPending(r.invite())) return r;
        if (r.menu().equals(guest.getOpenInventory().getTopInventory())) guest.closeInventory();
        requests.remove(guest.getUniqueId(), r);
        guest.sendMessage(GameError.format("ゲスト招待は無効になりました。再招待が必要です。"));
        return null;
    }

    // Closing a screen is not a refusal. Only the explicit decline button cancels it.
    public boolean reopen(Player guest, Runnable openCountry) {
        try {
            var r = pending(guest);
            if (r == null) return false;
            r.menu().setItem(4, button(Material.PAPER, "入国招待を見る"));
            requests.put(guest.getUniqueId(), new Request(r.sender(), r.invite(), r.menu(), openCountry));
            guest.sendMessage(r.sender().getName() + " さんからのゲスト招待です。");
            if (guest.openInventory(r.menu()) == null) guest.sendMessage(GameError.format("招待画面を開けません。画面を閉じてから招待状を使ってください。"));
            return true;
        } catch (SQLException e) {
            failure(guest, e);
            return false;
        }
    }

    @EventHandler
    public void drag(InventoryDragEvent event) {
        var r = requests.get(event.getWhoClicked().getUniqueId());
        if (r != null && r.menu().equals(event.getInventory())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void click(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player guest)) return;
        var r = requests.get(guest.getUniqueId());
        if (r == null || !r.menu().equals(event.getInventory())) return;
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot != 2 && slot != 6 && !(slot == 4 && r.openCountry() != null)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (requests.get(guest.getUniqueId()) != r || !guest.getOpenInventory().getTopInventory().equals(r.menu())) return;
            if (slot == 4) {
                guest.closeInventory();
                r.openCountry().run();
                return;
            }
            requests.remove(guest.getUniqueId());
            guest.closeInventory();
            if (slot == 6) cancel(r);
            else approve(guest, r.sender(), r.invite());
        });
    }

    void approve(Player guest, Player sender, Invite invite) {
        try {
            if (sender.isOnline() && guest.getUniqueId().equals(invite.guest())
                    && sender.getUniqueId().equals(invite.inviter())) {
                var inventory = sender.getInventory();
                for (int i = 0; i < inventory.getSize(); i++) {
                    var item = inventory.getItem(i);
                    if (!"guest_invitation".equals(ItemIdentity.get(item)) || item.getAmount() < 1) continue;
                    var remaining = item.getAmount() == 1 ? null : item.clone();
                    if (remaining != null) remaining.setAmount(item.getAmount() - 1);
                    inventory.setItem(i, remaining);
                    try {
                        guests.accept(invite);
                    } catch (UncertainTransactionException e) {
                        plugin.getLogger().severe("Guest ticket held for reconciliation: " + invite.token());
                        sender.sendMessage(GameError.format("招待券の処理結果が未確定です。再操作せず運営に連絡してください。"));
                        failure(guest, e);
                        return;
                    } catch (SQLException | RuntimeException e) {
                        inventory.setItem(i, item);
                        throw e;
                    }
                    guest.sendMessage("招待された国の領土で24時間建築・破壊できます。");
                    sender.sendMessage("ゲスト招待が承認されました。");
                    return;
                }
            }
            throw new IllegalArgumentException("招待者または招待アイテムを確認できません。");
        } catch (SQLException e) {
            failure(guest, e);
        } catch (IllegalArgumentException e) {
            guest.sendMessage(GameError.format(e.getMessage() + "再招待が必要です。"));
        }
        try {
            guests.cancel(invite);
        } catch (SQLException e) {
            failure(guest, e);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player actor)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        if (args.length < 3 || !"revoke".equalsIgnoreCase(args[0])) return false;
        try {
            String input = ScopeNames.join(args, 1, args.length - 1);
            int country = Integer.parseInt(ScopeNames.resolve(countries(guests.revocable(actor.getUniqueId())), input).id());
            UUID guest = PlayerTargets.uuid(sender, args[args.length - 1]);
            guests.revoke(country, guest, actor.getUniqueId());
            var r = requests.get(guest);
            if (r != null && r.invite().country() == country) {
                var player = plugin.getServer().getPlayer(guest);
                if (player != null && player.getOpenInventory().getTopInventory().equals(r.menu())) player.closeInventory();
                requests.remove(guest);
            }
            sender.sendMessage("ゲスト招待または資格を解除しました。");
        } catch (NumberFormatException e) {
            sender.sendMessage(GameError.format("国名を確認してください。"));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(GameError.format(e.getMessage()));
        } catch (SQLException e) {
            failure(sender, e);
        }
        return true;
    }

    private static List<Target> countries(List<GuestRepository.Revocable> entries) {
        return ScopeNames.labels(entries.stream().map(e -> new Target(String.valueOf(e.country()), e.name(), true))
                .distinct().toList());
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player actor) || args.length == 0) return List.of();
        if (args.length == 1) return CommandCompletions.filter(List.of("revoke"), args[0]);
        if (!args[0].equalsIgnoreCase("revoke")) return List.of();
        try {
            var entries = guests.revocable(actor.getUniqueId());
            var countries = countries(entries);
            var names = new java.util.ArrayList<>(ScopeNames.complete(countries, args, 1));
            if (args.length > 2) {
                String input = ScopeNames.join(args, 1, args.length - 1);
                for (var country : countries) {
                    if (!country.name().equalsIgnoreCase(input) && !country.id().equals(input)) continue;
                    var ids = entries.stream().filter(e -> country.id().equals(Integer.toString(e.country())))
                            .map(GuestRepository.Revocable::guest).collect(java.util.stream.Collectors.toSet());
                    var online = plugin.getServer().getOnlinePlayers().stream()
                            .filter(p -> ids.contains(p.getUniqueId())).toList();
                    names.addAll(CommandCompletions.filter(CommandCompletions.visibleNames(sender, online), args[args.length - 1]));
                }
            }
            return names;
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Cannot list revocable guests", e);
            return List.of();
        }
    }
}
