package jp.tyokore.kenkoku.presentation.currency;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Cycles the withdraw amount on a sneaking wallet use: 1 to 1000000 in
 * seven tenfold stages. The bundle UI of later currencies is not implemented.
 */
public final class WalletUseListener implements Listener {
    public static final List<Long> AMOUNTS = List.of(1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L);

    private final Map<UUID, Integer> stages = new HashMap<>();

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        var amount = use(event.getPlayer().getUniqueId(), event.getItem(), event.getPlayer().isSneaking());
        if (amount.isEmpty()) return;
        event.setCancelled(true);
        event.getPlayer().sendActionBar(Component.text("引き出し額: " + amount.getAsLong()));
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
