package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Gives the NPC spawn egg or places the NPC where the player looks. */
public final class NpcSpawnCommand implements CommandExecutor, TabCompleter {
    private final NpcSpawnEggListener placement;
    private final NpcDefinitionRepository definitions;

    public NpcSpawnCommand(NpcSpawnEggListener placement) {
        this(placement, null);
    }

    public NpcSpawnCommand(NpcSpawnEggListener placement, NpcDefinitionRepository definitions) {
        this.placement = placement;
        this.definitions = definitions;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NpcSpawnEggListener.PERMISSION)) return List.of();
        try {
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(List.of("egg", "place"), args[0]);
                case 2 -> definitions == null || !List.of("egg", "place").contains(args[0]) ? List.of() : npcIds(args[1]);
                default -> List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> npcIds(String prefix) throws SQLException {
        var ids = new ArrayList<String>();
        for (int id : definitions.npcIds()) ids.add(String.valueOf(id));
        return CommandCompletions.filter(ids, prefix);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        if (!player.hasPermission(NpcSpawnEggListener.PERMISSION)) {
            player.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length != 2) throw new IllegalArgumentException();
            int npcId = Integer.parseInt(args[1]);
            switch (args[0]) {
                case "egg" -> player.getInventory().addItem(NpcSpawnEggListener.egg(npcId));
                case "place" -> {
                    Block target = player.getTargetBlockExact(10);
                    if (target == null) {
                        player.sendMessage(GameError.format("設置先のブロックを10ブロック以内で見てください。"));
                        return true;
                    }
                    placement.place(player, npcId, target.getRelative(BlockFace.UP).getLocation().add(0.5, 0, 0.5));
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.usage("/npcspawn <egg|place> <NPC ID>"));
        }
        return true;
    }
}
