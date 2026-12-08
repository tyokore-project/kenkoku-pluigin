package jp.tyokore.kenkoku.infrastructure.item;

import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import org.bukkit.Server;
import org.bukkit.entity.Player;

/**
 * Runs embedded commands in order at operator level, with {@code @s} resolved
 * to the acquiring player. The player is never made an operator; commands are
 * dispatched by the console, so commands that require a player executor fail.
 */
public final class EmbeddedCommandExecutor {
    private final Server server;
    private final Logger logger;

    public EmbeddedCommandExecutor(Server server, Logger logger) {
        this.server = Objects.requireNonNull(server);
        this.logger = Objects.requireNonNull(logger);
    }

    /** Runs every command, continuing after failures like a function file. Returns the failure count. */
    public int execute(Player player, EmbeddedCommand embedded) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(embedded);
        int failed = 0;
        for (String command : embedded.commands()) {
            String resolved = command.replace("@s", player.getName());
            try {
                if (!server.dispatchCommand(server.getConsoleSender(), resolved)) {
                    failed++;
                    logger.warning("Embedded command was not handled: " + resolved);
                }
            } catch (RuntimeException e) {
                failed++;
                logger.log(Level.WARNING, "Embedded command failed: " + resolved, e);
            }
        }
        return failed;
    }
}
