package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import java.util.Locale;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.TabCompleteEvent;

public final class ScriptCompletions implements Listener {
    @EventHandler(ignoreCancelled = true)
    public void complete(TabCompleteEvent event) {
        if (!(event.getSender() instanceof Player)) return;
        String[] parts = event.getBuffer().split(" ", -1);
        if (parts.length < 2) return;
        List<String> options = switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "/kenkoku-country" -> List.of("king", "approvals");
            case "/kenkoku-points" -> List.of("raw");
            case "/kenkoku-trade" -> List.of();
            default -> null;
        };
        if (options != null) event.setCompletions(parts.length == 2
                ? CommandCompletions.filter(options, parts[1]) : List.of());
    }
}
