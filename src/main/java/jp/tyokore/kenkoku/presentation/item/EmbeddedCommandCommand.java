package jp.tyokore.kenkoku.presentation.item;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;

/** Embeds operator commands into the item held in the main hand. */
public final class EmbeddedCommandCommand implements CommandExecutor, TabCompleter {
    private static final String USAGE =
            "/kembed <acquire|pickup|cursor|move|use|consume|drop>[,...] [--consume|--keep] <command...>"
            + " | /kembed clear";

    private final EmbeddedCommandEditor editor;

    private final List<String> allowed;

    public EmbeddedCommandCommand(EmbeddedCommandEditor editor) {
        this(editor, List.of());
    }

    public EmbeddedCommandCommand(EmbeddedCommandEditor editor, List<String> allowed) {
        this.allowed = List.copyOf(allowed);
        this.editor = editor;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(EmbeddedCommandEditor.PERMISSION)) return List.of();
        if (args.length == 0 || args.length > 3) return List.of();
        try {
            if (args.length >= 2) {
                triggers(args[0]);
                if (args.length == 3) return consumeFlag(args[1]) ? CommandCompletions.filter(allowed, args[2]) : List.of();
                var options = new ArrayList<>(List.of("--consume", "--keep"));
                options.addAll(allowed);
                return CommandCompletions.filter(options, args[1]);
            }
            String previous = args[0].substring(0, args[0].lastIndexOf(',') + 1);
            Set<Trigger> used = previous.isEmpty() ? Set.of() : triggers(previous);
            var options = new ArrayList<String>();
            for (var trigger : Trigger.values()) {
                if (!used.contains(trigger)) options.add(previous + trigger.name().toLowerCase(Locale.ROOT));
            }
            if (previous.isEmpty()) options.add("clear");
            return CommandCompletions.filter(options, args[0]);
        } catch (IllegalArgumentException invalid) {
            return List.of();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(EmbeddedCommandEditor.PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        try {
            if (args.length == 1 && args[0].equals("clear")) {
                editor.clear(sender, item);
                player.sendMessage("§a埋め込みコマンドを削除しました。");
                return true;
            }
            if (args.length < 2) throw new IllegalArgumentException();
            Set<Trigger> triggers = triggers(args[0]);
            var existing = EmbeddedCommandEditor.read(item).filter(stored -> stored.triggers().equals(triggers));
            Boolean consume = switch (args[1]) {
                case "--consume" -> true;
                case "--keep" -> false;
                default -> existing.map(EmbeddedCommand::consume).orElse(false);
            };
            int start = consumeFlag(args[1]) ? 2 : 1;
            if (start >= args.length) throw new IllegalArgumentException();
            var commands = new ArrayList<String>();
            existing.ifPresent(stored -> commands.addAll(stored.commands()));
            commands.add(String.join(" ", Arrays.copyOfRange(args, start, args.length)));
            editor.write(sender, item, new EmbeddedCommand(triggers, consume, commands));
            player.sendMessage("§a埋め込みコマンドを設定しました(" + commands.size() + "件)"
                    + (consume ? "・実行後にアイテムを1個削除" : ""));
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.usage(USAGE));
        }
        return true;
    }

    private static Set<Trigger> triggers(String value) {
        var triggers = EnumSet.noneOf(Trigger.class);
        for (String name : value.split(",")) {
            if (!name.isBlank()) triggers.add(Trigger.valueOf(name.trim().toUpperCase(Locale.ROOT)));
        }
        if (triggers.isEmpty()) throw new IllegalArgumentException();
        return triggers;
    }

    private static boolean consumeFlag(String arg) {
        return arg.equals("--consume") || arg.equals("--keep");
    }
}
