package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import org.bukkit.command.CommandSender;

public final class CommandList {
    private CommandList() {}

    public static void section(CommandSender sender, String heading, List<String> names) {
        sender.sendMessage("§e## " + heading);
        if (names.isEmpty()) sender.sendMessage("§7- なし");
        for (String name : names) sender.sendMessage("§7- §f" + name);
    }

    public static void page(CommandSender sender, String heading, List<String> rows, String number, String command) {
        int page;
        int pages = Math.max(1, (rows.size() + 9) / 10);
        try {
            page = Integer.parseInt(number);
        } catch (NumberFormatException invalid) {
            page = 0;
        }
        if (page < 1 || page > pages) throw new IllegalArgumentException("ページは1〜" + pages + "で指定してください。");
        int start = (page - 1) * 10;
        section(sender, heading + " (" + page + "/" + pages + ")", rows.subList(start, Math.min(start + 10, rows.size())));
        if (pages > 1) sender.sendMessage("§7ページ移動: " + command + " <1〜" + pages + ">");
    }
}
