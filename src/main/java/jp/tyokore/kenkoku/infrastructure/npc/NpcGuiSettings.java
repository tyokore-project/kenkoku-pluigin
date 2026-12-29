package jp.tyokore.kenkoku.infrastructure.npc;

import jp.tyokore.kenkoku.domain.npc.NpcGuiType;
import org.bukkit.configuration.ConfigurationSection;

/**
 * The configured NPC screen type and the commands a Skript-drawn screen runs.
 * A blank command means that screen is not connected.
 */
public record NpcGuiSettings(NpcGuiType type, String teleportCommand, String tradeCommand) {
    public NpcGuiSettings {
        if (type == null) throw new IllegalArgumentException("npc.gui is required");
        teleportCommand = teleportCommand == null ? "" : teleportCommand;
        tradeCommand = tradeCommand == null ? "" : tradeCommand;
    }

    public static NpcGuiSettings from(ConfigurationSection config) {
        return new NpcGuiSettings(
                NpcGuiType.parse(config.getString("npc.gui", "normal")),
                config.getString("npc.teleport-display-command", ""),
                config.getString("npc.trade-display-command", ""));
    }
}
