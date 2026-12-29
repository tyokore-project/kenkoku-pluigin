package jp.tyokore.kenkoku.presentation.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** Shared tab-completion filtering for commands; candidates stay in the caller's order. */
public final class CommandCompletions {
    private static final List<String> SELECTORS = List.of("@p", "@s");

    private CommandCompletions() {}

    public static List<String> filter(Collection<String> candidates, String prefix) {
        String lowerPrefix = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        var result = new ArrayList<String>();
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) result.add(candidate);
        }
        return result;
    }

    public static List<String> words(Collection<String> names, String[] args, int start) {
        String input = String.join(" ", java.util.Arrays.copyOfRange(args, start, args.length));
        int offset = input.length() - args[args.length - 1].length();
        var result = new ArrayList<>(filter(names, input));
        if (offset == 0 && !input.isEmpty() && !input.startsWith("「")) result.addAll(filter(names, "「" + input));
        return result.stream().map(name -> name.substring(offset)).distinct().toList();
    }

    public static List<String> players(Collection<String> names, String prefix) {
        return players(names, SELECTORS, prefix);
    }

    public static List<String> players(Collection<String> names, Collection<String> selectors, String prefix) {
        var candidates = new ArrayList<>(names);
        candidates.addAll(selectors);
        return filter(candidates, prefix);
    }

    public static List<String> onlinePlayers(CommandSender sender, String prefix) {
        return players(visibleNames(sender, Bukkit.getOnlinePlayers()), prefix);
    }

    public static List<String> visibleNames(CommandSender sender, Collection<? extends Player> online) {
        var names = new ArrayList<String>();
        for (Player player : online) {
            if (sender instanceof Player viewer && !viewer.canSee(player)) continue;
            names.add(player.getName());
        }
        return names;
    }

}
