package jp.tyokore.kenkoku.presentation.currency;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shows the balance in the action bar only while a wallet is held in either hand. */
public final class WalletBalanceDisplay {
    private final Set<UUID> showing = new HashSet<>();

    /**
     * Decides whether this player's balance should be shown now.
     * Both hands are checked together, so a wallet in each hand still shows it once.
     */
    public boolean update(UUID player, boolean online, ItemStack mainHand, ItemStack offHand) {
        boolean show = online && (WalletFactory.isWallet(mainHand) || WalletFactory.isWallet(offHand));
        if (show) {
            showing.add(player);
            return true;
        }
        showing.remove(player);
        return false;
    }

    public boolean isShowing(UUID player) {
        return showing.contains(player);
    }

    /** Sends the balance when a wallet is held; call from a repeating task. */
    public void tick(Player player, long balance) {
        if (!update(player.getUniqueId(), player.isOnline(),
                player.getInventory().getItemInMainHand(), player.getInventory().getItemInOffHand())) {
            return;
        }
        player.sendActionBar(Component.text("残高: " + balance));
    }
}
