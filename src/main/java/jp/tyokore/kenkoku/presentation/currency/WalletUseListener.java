package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import jp.tyokore.kenkoku.application.currency.WalletService;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Cycles the withdraw amount on a sneaking wallet use: 1 to 1000000 in
 * seven tenfold stages. The bundle UI of later currencies is not implemented.
 */
public final class WalletUseListener implements Listener {
    public static final List<Long> AMOUNTS = List.of(1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L);

    private final Map<UUID, Integer> stages = new HashMap<>();
    private final WalletService wallets;

    public WalletUseListener(WalletService wallets) {
        this.wallets = wallets;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        stages.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        var player = event.getPlayer();
        if (player.isSneaking()) {
            var amount = use(player.getUniqueId(), event.getItem(), true);
            if (amount.isEmpty()) return;
            event.setCancelled(true);
            swing(event);
            player.sendActionBar(Component.text("引き出し額: " + amount.getAsLong()));
            return;
        }
        if (!WalletFactory.isWallet(event.getItem())) return;
        event.setCancelled(true);
        try {
            switch (wallets.withdraw(player, amount(player.getUniqueId()))) {
                case WITHDRAWN -> {
                    swing(event);
                    player.sendMessage(Component.text("紙幣を引き出しました"));
                }
                case INSUFFICIENT_BALANCE -> player.sendMessage(GameError.component("残高が不足しています。"));
                case SAVE_FAILED, DELIVERY_FAILED -> player.sendMessage(GameError.component("引き出しに失敗しました。運営に連絡してください。"));
                case PENDING_RECOVERY -> player.sendMessage(GameError.component("前回の紙幣処理が未確定のため実行できません。運営に連絡してください。"));
            }
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.component("引き出しに失敗しました。"));
        }
    }

    private static void swing(PlayerInteractEvent event) {
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) {
            event.getPlayer().swingOffHand();
        } else {
            event.getPlayer().swingMainHand();
        }
    }

    /** Advances the stage for a sneaking wallet use; empty for any other item or action. */
    public OptionalLong use(UUID player, ItemStack item, boolean sneaking) {
        if (!sneaking || !WalletFactory.isWallet(item)) return OptionalLong.empty();
        int stage = (stages.getOrDefault(player, -1) + 1) % AMOUNTS.size();
        stages.put(player, stage);
        return OptionalLong.of(AMOUNTS.get(stage));
    }

    /** The stage currently selected for the player, 1 by default. */
    public long amount(UUID player) {
        return AMOUNTS.get(Math.max(0, stages.getOrDefault(player, -1)));
    }
}
