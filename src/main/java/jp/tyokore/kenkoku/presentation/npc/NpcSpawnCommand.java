package jp.tyokore.kenkoku.presentation.npc;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Gives the NPC spawn egg or places the NPC where the player looks. */
public final class NpcSpawnCommand implements CommandExecutor {
    private final NpcSpawnEggListener placement;

    public NpcSpawnCommand(NpcSpawnEggListener placement) {
        this.placement = placement;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cプレイヤー専用コマンドです。");
            return true;
        }
        if (!player.hasPermission(NpcSpawnEggListener.PERMISSION)) {
            player.sendMessage("§c権限がありません。");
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
                        player.sendMessage("§c設置先のブロックを10ブロック以内で見てください。");
                        return true;
                    }
                    placement.place(player, npcId, target.getRelative(BlockFace.UP).getLocation().add(0.5, 0, 0.5));
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c使い方: /npcspawn <egg|place> <NPC ID>");
        }
        return true;
    }
}
