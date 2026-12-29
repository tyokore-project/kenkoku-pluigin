package jp.tyokore.kenkoku.application.point;

import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import org.bukkit.World;

/** Checks the conditions of one teleport before anything moves or is charged. */
public final class TeleportValidator {
    public enum Result { OK, INVALID_AMOUNT, WORLD_NOT_LOADED, DIMENSION_MISMATCH, INSUFFICIENT_BALANCE }

    private final BalanceRepository balances;
    private final Function<String, World> worlds;

    public TeleportValidator(BalanceRepository balances, Function<String, World> worlds) {
        this.balances = Objects.requireNonNull(balances);
        this.worlds = Objects.requireNonNull(worlds);
    }

    public Result validate(TeleportPoint point, long fee, UUID player) throws SQLException {
        Objects.requireNonNull(point);
        Objects.requireNonNull(player);
        if (fee < 0) return Result.INVALID_AMOUNT;
        World world = worlds.apply(point.world());
        if (world == null) return Result.WORLD_NOT_LOADED;
        if (!world.getKey().toString().equals(point.dimension())) return Result.DIMENSION_MISMATCH;
        if (balances.get(player) < fee) return Result.INSUFFICIENT_BALANCE;
        return Result.OK;
    }
}
