package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationItem;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEvent;

import java.util.function.BiPredicate;

/**
 * Opens the invitation approval UI from the invitation item. NORMAL and
 * SKRIPT both use the Skript GUI; ORIGINAL uses the shared country menu.
 */
public final class CountryInvitationListener implements Listener {
    /** The Skript command that owns the invitation approval GUI. */
    public static final String APPROVALS_COMMAND = "kenkoku-country approvals";

    private final NpcGuiSettings settings;
    private final boolean skriptAvailable;
    private final CountryMenu menu;
    private final BiPredicate<Player, Runnable> reopenGuest;

    public CountryInvitationListener(NpcGuiSettings settings, boolean skriptAvailable, CountryMenu menu) {
        this(settings, skriptAvailable, menu, (player, reopen) -> false);
    }

    public CountryInvitationListener(NpcGuiSettings settings, boolean skriptAvailable, CountryMenu menu,
                                     BiPredicate<Player, Runnable> reopenGuest) {
        this.menu = menu;
        this.settings = settings;
        this.skriptAvailable = skriptAvailable;
        this.reopenGuest = reopenGuest;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        if (!CountryInvitationItem.isInvitationItem(event.getItem())) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        if (!reopenGuest.test(player, () -> openCountry(player))) {
            openCountry(player);
        }
    }

    private void openCountry(Player player) {
        if (settings.type() == NpcGuiType.ORIGINAL) {
            menu.inbox(player);
            return;
        }
        if (!skriptAvailable) {
            player.sendMessage(GameError.component("この UI には Skript が必要です。"));
            return;
        }
        player.performCommand(APPROVALS_COMMAND);
    }
}
