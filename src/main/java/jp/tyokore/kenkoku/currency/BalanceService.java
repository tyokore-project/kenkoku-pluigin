package jp.tyokore.kenkoku.currency;

import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;

public final class BalanceService {
    private final BalanceRepository balances;

    public BalanceService(BalanceRepository balances) {
        this.balances = Objects.requireNonNull(balances);
    }

    public boolean deposit(UUID player, long amount) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(amount);
        return balances.store().execute(connection -> {
            try (var statement = connection.prepareStatement("""
                    INSERT INTO balances VALUES (?, ?)
                    ON CONFLICT(player_uuid) DO UPDATE SET amount = balances.amount + excluded.amount
                    WHERE balances.amount <= ?
                    """)) {
                statement.setString(1, player.toString());
                statement.setLong(2, amount);
                statement.setLong(3, Long.MAX_VALUE - amount);
                return statement.executeUpdate() == 1;
            }
        });
    }

    public boolean withdraw(UUID player, long amount) throws SQLException {
        Objects.requireNonNull(player);
        AmountValidator.requireNonNegative(amount);
        return balances.store().execute(connection -> {
            if (amount == 0) return true;
            try (var statement = connection.prepareStatement("""
                    UPDATE balances SET amount = amount - ? WHERE player_uuid = ? AND amount >= ?
                    """)) {
                statement.setLong(1, amount);
                statement.setString(2, player.toString());
                statement.setLong(3, amount);
                return statement.executeUpdate() == 1;
            }
        });
    }
}
