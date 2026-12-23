package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationItem;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Opens the invitation approval UI from the invitation item. NORMAL and
 * SKRIPT both use the Skript GUI; ORIGINAL is a later implementation.
 */
public final class CountryInvitationListener implements Listener {
    /** The Skript command that owns the invitation approval GUI. */
    public static final String APPROVALS_COMMAND = "kenkoku-country approvals";

    private final NpcGuiSettings settings;
    private final boolean skriptAvailable;

    public CountryInvitationListener(NpcGuiSettings settings, boolean skriptAvailable) {
        this.settings = settings;
        this.skriptAvailable = skriptAvailable;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        if (!CountryInvitationItem.isInvitationItem(event.getItem())) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        if (settings.type() == NpcGuiType.ORIGINAL) {
            player.sendMessage(Component.text("この UI はまだ対応していません。"));
            return;
        }
        if (!skriptAvailable) {
            player.sendMessage(Component.text("この UI には Skript が必要です。"));
            return;
        }
        player.performCommand(APPROVALS_COMMAND);
    }
}
