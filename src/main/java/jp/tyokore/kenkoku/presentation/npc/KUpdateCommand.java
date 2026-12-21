package jp.tyokore.kenkoku.presentation.npc;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.stream.Collectors;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** Updates the item and NPC definition folders and replaces the placed NPCs in one run. */
public final class KUpdateCommand implements CommandExecutor, TabCompleter {
    private final NpcRefreshService refresh;
    private final NpcReloadService reload;
    private final Path npcDirectory;
    private final Path tradeDirectory;
    private final Path itemDirectory;
    private final Path systemItemDirectory;
    private final String format;
    private final java.util.function.BooleanSupplier roleReload;

    public KUpdateCommand(NpcRefreshService refresh, NpcReloadService reload, Path npcDirectory,
            Path tradeDirectory, Path itemDirectory, String format, Path systemItemDirectory,
            java.util.function.BooleanSupplier roleReload) {
        this.refresh = refresh;
        this.reload = reload;
        this.npcDirectory = npcDirectory;
        this.tradeDirectory = tradeDirectory;
        this.itemDirectory = itemDirectory;
        this.format = format;
        this.systemItemDirectory = systemItemDirectory;
        this.roleReload = roleReload;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        // No arguments: the executor ignores any given args, so nothing to complete.
        return List.of();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NpcSpawnEggListener.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            var items = reload.reloadItems(itemDirectory, format);
            var result = refresh.refresh(npcDirectory, tradeDirectory, format);
            sender.sendMessage("§a=== 更新結果 ===");
            sender.sendMessage("§7アイテム: §a成功 " + items.applied().size() + "件 §c不正 " + items.failed().size() + "件");
            try {
                jp.tyokore.kenkoku.infrastructure.item.SystemItems.load(systemItemDirectory);
                sender.sendMessage("§7システムアイテム: §a再読み込みしました");
            } catch (IOException | IllegalArgumentException e) {
                sender.sendMessage("§cシステムアイテム: 再読み込みに失敗しました（" + e.getMessage() + "）");
            }
            try {
                sender.sendMessage(roleReload.getAsBoolean()
                        ? "§7役職: §a再読み込みしました"
                        : "§c役職: 再読み込みに失敗しました");
            } catch (RuntimeException e) {
                sender.sendMessage("§c役職: 再読み込みに失敗しました（" + e.getMessage() + "）");
            }
            sender.sendMessage("§7NPC: §a成功 " + result.updated() + "件 §c失敗 " + result.failed()
                    + "件 §e消失 " + result.missing() + "件 §cファイル不正 " + result.rejectedFiles() + "件");
            if (!result.applied().isEmpty()) {
                sender.sendMessage("§7適用ID: "
                        + result.applied().stream().map(String::valueOf).collect(Collectors.joining(", ")));
            }
        } catch (IOException | SQLException e) {
            sender.sendMessage("§c更新に失敗しました。");
        }
        return true;
    }
}
