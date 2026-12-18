package jp.tyokore.kenkoku.infrastructure.item;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import org.bukkit.Server;
import org.bukkit.entity.Player;

/**
 * Runs embedded commands in order at operator level, with {@code @s} resolved
 * to the acquiring player. The player is never made an operator; commands are
 * dispatched by the console, so commands that require a player executor fail.
 * Only command names in {@code allowedCommands} may run, and every run is logged.
 */
public final class EmbeddedCommandExecutor {
    private final Server server;
    private final Logger logger;
    private final Set<String> allowedCommands;

    public EmbeddedCommandExecutor(Server server, Logger logger, Set<String> allowedCommands) {
        this.server = Objects.requireNonNull(server);
        this.logger = Objects.requireNonNull(logger);
        this.allowedCommands = Set.copyOf(Objects.requireNonNull(allowedCommands).stream()
                .map(EmbeddedCommandExecutor::normalize)
                .toList());
    }

    /** Runs every allowed command, continuing after failures like a function file. Returns the failure count. */
    public int execute(Player player, EmbeddedCommand embedded) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(embedded);
        int failed = 0;
        for (String command : embedded.commands()) {
            String resolved = command.replace("@s", player.getName());
            String name = commandName(resolved);
            if (!allowedCommands.contains(name)) {
                failed++;
                logger.warning("Embedded command is not allowed: " + name + " for " + player.getUniqueId());
                continue;
            }
            logger.info("Embedded command for " + player.getUniqueId() + " (" + player.getName() + "): "
                    + describe(resolved));
            try {
                if (!server.dispatchCommand(server.getConsoleSender(), resolved)) {
                    failed++;
                    logger.warning("Embedded command was not handled: " + describe(resolved));
                }
            } catch (RuntimeException e) {
                failed++;
                logger.log(Level.WARNING, "Embedded command failed: " + describe(resolved), e);
            }
        }
        return failed;
    }

    private static String commandName(String command) {
        String trimmed = command.stripLeading();
        if (trimmed.startsWith("/")) trimmed = trimmed.substring(1).stripLeading();
        int space = trimmed.indexOf(' ');
        return (space < 0 ? trimmed : trimmed.substring(0, space)).toLowerCase(Locale.ROOT);
    }

    /** Allowlist entries may be written with a leading slash or mixed case. */
    private static String normalize(String value) {
        String trimmed = value.trim();
        if (trimmed.startsWith("/")) trimmed = trimmed.substring(1).trim();
        return trimmed.toLowerCase(Locale.ROOT);
    }

    /** Keeps the audit log free of argument values, which may contain secrets. */
    private static String describe(String command) {
        return commandName(command) + " (" + (command.stripLeading().split("\\s+").length - 1) + " args)";
    }
}
