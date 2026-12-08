package jp.tyokore.kenkoku.application.currency;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import org.bukkit.inventory.ItemStack;

/** Deposits the value of exactly one banknote per use. */
public final class BanknoteService {
    public enum DepositResult { DEPOSITED, DUPLICATE, LIMIT_REACHED, SAVE_FAILED }

    public record Use(DepositResult result, long value) {}

    private final BalanceRepository balances;
    private final Map<UUID, Integer> lastUseTick = new HashMap<>();

    public BanknoteService(BalanceRepository balances) {
        this.balances = Objects.requireNonNull(balances);
    }

    /** Reads one note's value, ignoring a repeated event for the same player and tick. */
    public Use use(UUID player, ItemStack note, int tick) {
        Objects.requireNonNull(player);
        long value = BanknoteFactory.value(note);
        if (Objects.equals(lastUseTick.put(player, tick), tick)) return new Use(DepositResult.DUPLICATE, 0);
        try {
            return balances.deposit(player, value)
                    ? new Use(DepositResult.DEPOSITED, value)
                    : new Use(DepositResult.LIMIT_REACHED, 0);
        } catch (SQLException e) {
            return new Use(DepositResult.SAVE_FAILED, 0);
        }
    }
}
