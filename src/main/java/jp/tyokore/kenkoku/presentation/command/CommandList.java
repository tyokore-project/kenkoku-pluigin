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
}
