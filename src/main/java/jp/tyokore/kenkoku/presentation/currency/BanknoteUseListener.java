package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.util.function.IntSupplier;
import jp.tyokore.kenkoku.application.currency.BanknoteService;
import jp.tyokore.kenkoku.application.currency.BanknoteService.DepositResult;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/** Deposits one banknote per use, never the whole stack. */
public final class BanknoteUseListener implements Listener {
    private final BanknoteService service;
    private final IntSupplier currentTick;
    private final CurrencySettings currency;

    public BanknoteUseListener(BanknoteService service, CurrencySettings currency) {
        this(service, Bukkit::getCurrentTick, currency);
    }

    BanknoteUseListener(BanknoteService service, IntSupplier currentTick, CurrencySettings currency) {
        this.service = service;
        this.currentTick = currentTick;
        this.currency = currency;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        service.forget(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        ItemStack item = event.getItem();
        if (item == null || !BanknoteFactory.IDENTIFIER.equals(ItemIdentity.get(item))) return;
        var hand = event.getHand();
        if (hand == null) return;
        var player = event.getPlayer();
        var inventory = player.getInventory();
        var held = inventory.getItem(hand);
        if (!item.equals(held)) return;
        event.setCancelled(true);
        BanknoteService.Use use;
        try {
            use = service.use(player.getUniqueId(), item, currentTick.getAsInt(), amount -> {
                var stack = item.clone();
                stack.setAmount(amount);
                inventory.setItem(hand, amount == 0 ? null : stack);
                var saved = inventory.getItem(hand);
                if (amount == 0 ? saved != null && !saved.getType().isAir() : !stack.equals(saved)) {
                    throw new IllegalStateException("Banknote stack update failed");
                }
                player.saveData();
            });
        } catch (IllegalArgumentException notANote) {
            player.sendMessage(GameError.component("この紙幣は現在利用できません。"));
            return;
        }
        if (use.result() == DepositResult.PENDING_RECOVERY) {
            event.getPlayer().sendMessage(GameError.component("前回の紙幣処理が未確定のため入金できません。運営に連絡してください。"));
            return;
        }
        if (use.result() == DepositResult.SAVE_FAILED) {
            event.getPlayer().sendMessage(GameError.component("紙幣処理の結果が不明です。操作を繰り返さず運営に連絡してください。"));
            return;
        }
        if (use.result() != DepositResult.DEPOSITED) return;
        service.confirm(player.getUniqueId());
        swing(event);
        var currency = use.coin() == null ? this.currency : new CurrencySettings(use.coin().name(), use.coin().unit());
        String prefix = use.coin() == null ? "" : currency.name() + " ";
        event.getPlayer().sendActionBar(Component.text(prefix + (use.balance() >= 0
                ? currency.balance(use.balance())
                : "入金: " + currency.display(use.value()))));
    }

    private static void swing(PlayerInteractEvent event) {
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
            event.getPlayer().swingOffHand();
        } else {
            event.getPlayer().swingMainHand();
        }
    }
}
