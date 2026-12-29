package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import org.bukkit.command.CommandSender;

public final class CommandList {
    private CommandList() {}

    /** Paging a reload report must never repeat the reload itself. */
    public static final class Report {
        private final String title;
        private final String command;
        private List<String> last;

        public Report(String title, String command) {
            this.title = title;
            this.command = command;
        }

        public void publish(CommandSender sender, List<String> names) {
            last = List.copyOf(names);
            if (last.size() > 10) show(sender, "1");
            else if (!last.isEmpty()) section(sender, title, last);
        }

        public void show(CommandSender sender, String number) {
            if (last == null) {
                sender.sendMessage("§eまだ更新結果がありません。");
                return;
            }
            try {
                page(sender, title + "（直近の更新）", last, number, command);
            } catch (IllegalArgumentException invalid) {
                sender.sendMessage(GameError.format(invalid.getMessage()));
            }
        }
    }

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
