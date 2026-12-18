package jp.tyokore.kenkoku.presentation.currency;

import java.util.function.IntSupplier;
import jp.tyokore.kenkoku.application.currency.BanknoteService;
import jp.tyokore.kenkoku.application.currency.BanknoteService.DepositResult;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

/** Deposits one banknote per use, never the whole stack. */
public final class BanknoteUseListener implements Listener {
    private final BanknoteService service;
    private final IntSupplier currentTick;

    public BanknoteUseListener(BanknoteService service) {
        this(service, Bukkit::getCurrentTick);
    }

    BanknoteUseListener(BanknoteService service, IntSupplier currentTick) {
        this.service = service;
        this.currentTick = currentTick;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        ItemStack item = event.getItem();
        if (item == null || item.getType() != BanknoteFactory.MATERIAL) return;
        BanknoteService.Use use;
        try {
            use = service.use(event.getPlayer().getUniqueId(), item, currentTick.getAsInt());
        } catch (IllegalArgumentException notANote) {
            return;
        }
        if (use.result() == DepositResult.PENDING_RECOVERY) {
            event.getPlayer().sendMessage(Component.text("前回の紙幣処理が未確定のため入金できません。運営に連絡してください。"));
            return;
        }
        if (use.result() == DepositResult.SAVE_FAILED) {
            event.getPlayer().sendMessage(Component.text("紙幣処理の結果が不明です。操作を繰り返さず運営に連絡してください。"));
            return;
        }
        if (use.result() != DepositResult.DEPOSITED) return;
        event.setCancelled(true);
        swing(event);
        item.setAmount(item.getAmount() - 1);
        service.confirm(event.getPlayer().getUniqueId());
        event.getPlayer().sendActionBar(Component.text("入金: " + use.value()));
    }

    private static void swing(PlayerInteractEvent event) {
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
            event.getPlayer().swingOffHand();
        } else {
            event.getPlayer().swingMainHand();
        }
    }
}
