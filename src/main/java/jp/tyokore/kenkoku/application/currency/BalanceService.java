package jp.tyokore.kenkoku.application.currency;

import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;

import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;

public final class BalanceService {
    private final BalanceRepository balances;

    public BalanceService(BalanceRepository balances) {
        this.balances = Objects.requireNonNull(balances);
    }

    public boolean deposit(UUID player, long amount) throws SQLException {
        return balances.deposit(player, amount);
    }

    public boolean withdraw(UUID player, long amount) throws SQLException {
        return balances.withdraw(player, amount);
    }
}
