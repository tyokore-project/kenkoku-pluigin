package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import jp.tyokore.kenkoku.infrastructure.country.CountryManagementItem;
import jp.tyokore.kenkoku.infrastructure.npc.NpcGuiSettings;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * Opens the country management UI from the management item. NORMAL and
 * SKRIPT both use the Skript GUI; ORIGINAL is a later implementation.
 */
public final class CountryManagementListener implements Listener {
    /** The Skript command that owns the king GUI. */
    public static final String KING_COMMAND = "kenkoku-country king";

    private final NpcGuiSettings settings;
    private final boolean skriptAvailable;

    public CountryManagementListener(NpcGuiSettings settings, boolean skriptAvailable) {
        this.settings = settings;
        this.skriptAvailable = skriptAvailable;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick()) return;
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        if (!CountryManagementItem.isManagementItem(event.getItem())) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        if (settings.type() == NpcGuiType.ORIGINAL) {
            player.sendMessage(GameError.component("この UI はまだ対応していません。"));
            return;
        }
        if (!skriptAvailable) {
            player.sendMessage(GameError.component("この UI には Skript が必要です。"));
            return;
        }
        player.performCommand(KING_COMMAND);
    }
}
