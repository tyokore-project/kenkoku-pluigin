package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;

import java.sql.SQLException;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

public final class PlayerBalanceListener implements Listener {
    private final BalanceRepository balances;
    private final Logger logger;

    public PlayerBalanceListener(BalanceRepository balances, Logger logger) {
        this.balances = balances;
        this.logger = logger;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        initialize(event.getPlayer());
    }

    public void initialize(Player player) {
        try {
            balances.initialize(player.getUniqueId());
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Player balance initialization failed", e);
            player.sendMessage(GameError.format("残高を読み込めませんでした。運営に連絡してください。"));
        }
    }
}
