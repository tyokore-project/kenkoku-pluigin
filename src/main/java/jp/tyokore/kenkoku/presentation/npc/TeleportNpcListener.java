package jp.tyokore.kenkoku.presentation.npc;

import java.sql.SQLException;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;

/**
 * Sends players who talk to a teleport-type NPC to the Skript point list.
 * This type needs no fixed trades; trade NPCs are left to their own view.
 */
public final class TeleportNpcListener implements Listener {
    private final NpcDefinitionRepository definitions;
    private final String displayCommand;

    public TeleportNpcListener(NpcDefinitionRepository definitions, String displayCommand) {
        this.definitions = definitions;
        this.displayCommand = displayCommand;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager npc)) return;
        Integer id = NpcSpawner.definitionId(npc);
        if (id == null) return;
        NpcFileDefinition stored;
        try {
            stored = definitions.npc(id).orElse(null);
        } catch (SQLException e) {
            return;
        }
        if (stored == null || stored.type() != NpcFileDefinition.Type.TELEPORT) return;
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (displayCommand == null || displayCommand.isBlank()) {
            player.sendMessage("§cポイント一覧は現在利用できません。");
            return;
        }
        player.performCommand(displayCommand);
    }
}
