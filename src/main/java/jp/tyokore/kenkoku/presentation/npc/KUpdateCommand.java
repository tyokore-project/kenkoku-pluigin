package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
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

    private final jp.tyokore.kenkoku.presentation.command.CommandList.Report report = new jp.tyokore.kenkoku.presentation.command.CommandList.Report("NPC名", "/kupdate");

    private static void reportFailure(CommandSender sender, String message, Exception failure) {
        java.util.logging.Logger.getLogger(KUpdateCommand.class.getName())
                .log(java.util.logging.Level.WARNING, message, failure);
        sender.sendMessage(GameError.format(message));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NpcSpawnEggListener.PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        if (args.length > 0) {
            report.show(sender, args.length == 1 ? args[0] : "");
            return true;
        }
        try {
            var items = reload.reloadItems(itemDirectory, format);
            var result = refresh.refresh(npcDirectory, tradeDirectory, format);
            sender.sendMessage("§a=== 更新結果 ===");
            sender.sendMessage("§e## アイテム");
            sender.sendMessage("§7- 成功: §a" + items.applied().size() + "件");
            sender.sendMessage("§7- 不正: §c" + items.failed().size() + "件");
            sender.sendMessage("§e## 定義の再読み込み");
            try {
                jp.tyokore.kenkoku.infrastructure.item.SystemItems.load(systemItemDirectory);
                sender.sendMessage("§7- システムアイテム: §a再読み込みしました");
            } catch (IOException | IllegalArgumentException e) {
                reportFailure(sender, "システムアイテムの再読み込みに失敗しました。", e);
            }
            try {
                sender.sendMessage(roleReload.getAsBoolean()
                        ? "§7- 役職: §a再読み込みしました"
                        : GameError.format("役職の再読み込みに失敗しました。"));
            } catch (RuntimeException e) {
                reportFailure(sender, "役職の再読み込みに失敗しました。", e);
            }
            sender.sendMessage("§e## NPC");
            NpcUpdateCommand.showResult(sender, result);
            report.publish(sender, result.applied());
        } catch (IOException | SQLException e) {
            reportFailure(sender, "更新に失敗しました。", e);
        }
        return true;
    }
}
