package jp.tyokore.kenkoku.application.point;

import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * One shared teleport path for the normal fee and an operator-specified fee.
 * The fee is charged only after the move succeeded; the move result and the
 * charge result are reported separately and nothing is refunded automatically.
 */
public final class TeleportService {
    public static final long DEFAULT_FEE = 1000;

    public enum Result {
        TELEPORTED, TELEPORT_REJECTED, INVALID_AMOUNT, WORLD_NOT_LOADED, DIMENSION_MISMATCH,
        INSUFFICIENT_BALANCE,
        /** The player moved but the balance no longer covered the fee. */
        UNCHARGED_MOVE,
        /** The player moved but the charge may or may not have been saved. */
        UNCERTAIN_CHARGE
    }

    private final BalanceRepository balances;
    private final TeleportValidator validator;
    private final Logger logger;

    public TeleportService(BalanceRepository balances, TeleportValidator validator, Logger logger) {
        this.balances = Objects.requireNonNull(balances);
        this.validator = Objects.requireNonNull(validator);
        this.logger = Objects.requireNonNull(logger);
    }

    public Result teleport(Player player, TeleportPoint point, Location destination, long fee)
            throws SQLException {
        return teleport(player, point, destination, fee, 0);
    }

    public Result teleport(Player player, TeleportPoint point, Location destination, long fee, long share)
            throws SQLException {
        if (share < 0 || share > fee) return Result.INVALID_AMOUNT;
        Objects.requireNonNull(player);
        Objects.requireNonNull(destination);
        switch (validator.validate(point, fee, player.getUniqueId())) {
            case INVALID_AMOUNT -> { return Result.INVALID_AMOUNT; }
            case WORLD_NOT_LOADED -> { return Result.WORLD_NOT_LOADED; }
            case DIMENSION_MISMATCH -> { return Result.DIMENSION_MISMATCH; }
            case INSUFFICIENT_BALANCE -> { return Result.INSUFFICIENT_BALANCE; }
            case OK -> { }
        }
        boolean moved;
        try {
            moved = player.teleport(destination);
        } catch (RuntimeException e) {
            moved = false;
        }
        if (!moved) return Result.TELEPORT_REJECTED;
        try {
            if (share == 0 ? balances.withdraw(player.getUniqueId(), fee)
                    : balances.settleFare(player.getUniqueId(), point, fee, share)) return Result.TELEPORTED;
            logger.warning("Teleport moved without charge: player=" + player.getUniqueId()
                    + " point=" + point.name() + " fee=" + fee);
            return Result.UNCHARGED_MOVE;
        } catch (IllegalArgumentException e) {
            logger.log(Level.WARNING, "Teleport settlement rejected for " + player.getUniqueId(), e);
            return Result.UNCHARGED_MOVE;
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Teleport charge outcome is uncertain: player=" + player.getUniqueId()
                    + " point=" + point.name() + " fee=" + fee, e);
            return Result.UNCERTAIN_CHARGE;
        }
    }
}
