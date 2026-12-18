package jp.tyokore.kenkoku.presentation.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Shared tab-completion filtering for commands; candidates stay in the caller's order. */
public final class CommandCompletions {
    private static final List<String> SELECTORS = List.of("@p", "@a", "@r", "@s");

    private CommandCompletions() {}

    public static List<String> filter(Collection<String> candidates, String prefix) {
        String lowerPrefix = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        var result = new ArrayList<String>();
        for (String candidate : candidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(lowerPrefix)) result.add(candidate);
        }
        return result;
    }

    public static List<String> players(Collection<String> names, String prefix) {
        return players(names, SELECTORS, prefix);
    }

    public static List<String> players(Collection<String> names, Collection<String> selectors, String prefix) {
        var candidates = new ArrayList<>(names);
        candidates.addAll(selectors);
        return filter(candidates, prefix);
    }

    public static List<String> onlinePlayers(String prefix) {
        return players(onlinePlayerNames(), prefix);
    }

    public static List<String> onlinePlayerNames() {
        var names = new ArrayList<String>();
        for (Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
        return names;
    }

    public static List<String> playerIds(Collection<UUID> ids, String prefix) {
        var candidates = new ArrayList<String>();
        for (UUID id : ids) candidates.add(id.toString());
        return filter(candidates, prefix);
    }

    public static List<String> onlinePlayerIds(String prefix) {
        var ids = new ArrayList<UUID>();
        for (Player player : Bukkit.getOnlinePlayers()) ids.add(player.getUniqueId());
        return playerIds(ids, prefix);
    }
}
