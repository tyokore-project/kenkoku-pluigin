package jp.tyokore.kenkoku.presentation.npc;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** Updates every definition folder and replaces the placed NPCs in one run. */
public final class KUpdateCommand implements CommandExecutor {
    private final NpcRefreshService refresh;
    private final NpcReloadService reload;
    private final Path npcDirectory;
    private final Path tradeDirectory;
    private final Path itemDirectory;
    private final Path countryDirectory;
    private final String format;

    public KUpdateCommand(NpcRefreshService refresh, NpcReloadService reload, Path npcDirectory,
            Path tradeDirectory, Path itemDirectory, Path countryDirectory, String format) {
        this.refresh = refresh;
        this.reload = reload;
        this.npcDirectory = npcDirectory;
        this.tradeDirectory = tradeDirectory;
        this.itemDirectory = itemDirectory;
        this.countryDirectory = countryDirectory;
        this.format = format;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(NpcSpawnEggListener.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            var items = reload.reloadItems(itemDirectory, format);
            var countries = reload.reloadCountries(countryDirectory, format);
            var result = refresh.refresh(npcDirectory, tradeDirectory, format);
            sender.sendMessage("§a更新: アイテム 成功 " + items.applied().size() + "件・不正 " + items.failed().size()
                    + "件、国 成功 " + countries.applied().size() + "件・不正 " + countries.failed().size()
                    + "件、NPC 成功 " + result.updated() + "件・失敗 " + result.failed()
                    + "件・消失 " + result.missing() + "件・ファイル不正 " + result.rejectedFiles() + "件");
        } catch (IOException | SQLException e) {
            sender.sendMessage("§c更新に失敗しました。");
        }
        return true;
    }
}
