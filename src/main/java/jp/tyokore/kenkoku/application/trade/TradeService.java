package jp.tyokore.kenkoku.application.trade;

import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;

public final class TradeService {
    private final BalanceRepository balances;

    public TradeService(BalanceRepository balances) {
        this.balances = Objects.requireNonNull(balances);
    }

    public boolean settleCurrency(UUID player, long cost, long reward) throws SQLException {
        return balances.settle(player, cost, reward);
    }
}
