package jp.tyokore.kenkoku.presentation.npc;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.stream.Collectors;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** Runs one NPC update: definition files into the database, then every placed NPC is replaced. */
public final class NpcUpdateCommand implements CommandExecutor {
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

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NpcSpawnEggListener.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            var result = service.refresh(npcDirectory, tradeDirectory, format);
            String ids = result.applied().isEmpty() ? ""
                    : "、ID: " + result.applied().stream().map(String::valueOf).collect(Collectors.joining(", "));
            sender.sendMessage("§aNPC 更新: 成功 " + result.updated() + "件、失敗 " + result.failed()
                    + "件、消失 " + result.missing() + "件、ファイル不正 " + result.rejectedFiles() + "件" + ids);
        } catch (IOException | SQLException e) {
            sender.sendMessage("§cNPC の更新に失敗しました。");
        }
        return true;
    }
}
