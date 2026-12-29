package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import jp.tyokore.kenkoku.presentation.command.CommandList;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** Runs one NPC update: definition files into the database, then every placed NPC is replaced. */
public final class NpcUpdateCommand implements CommandExecutor, TabCompleter {
    private final NpcRefreshService service;
    private final Path npcDirectory;
    private final Path tradeDirectory;
    private final String format;

    public NpcUpdateCommand(NpcRefreshService service, Path npcDirectory, Path tradeDirectory, String format) {
        this.service = service;
        this.npcDirectory = npcDirectory;
        this.tradeDirectory = tradeDirectory;
        this.format = format;
    }

    private final jp.tyokore.kenkoku.presentation.command.CommandList.Report report = new jp.tyokore.kenkoku.presentation.command.CommandList.Report("NPC名", "/npcupdate");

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
            var result = service.refresh(npcDirectory, tradeDirectory, format);
            sender.sendMessage("§a=== NPC 更新 ===");
            showResult(sender, result);
            report.publish(sender, result.applied());
        } catch (IOException | SQLException e) {
            sender.sendMessage(GameError.format("NPC の更新に失敗しました。"));
        }
        return true;
    }

    static void showResult(CommandSender sender, NpcRefreshService.RefreshResult result) {
        sender.sendMessage("§7- 成功: §a" + result.updated() + "件");
        sender.sendMessage("§7- 失敗: §c" + result.failed() + "件");
        sender.sendMessage("§7- 消失: §e" + result.missing() + "件");
        sender.sendMessage("§7- ファイル不正: §c" + result.rejectedFiles() + "件");
    }
}
