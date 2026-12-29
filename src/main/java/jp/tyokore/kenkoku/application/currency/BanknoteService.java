package jp.tyokore.kenkoku.application.currency;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Kind;
import org.bukkit.inventory.ItemStack;

/** Deposits the value of exactly one banknote per use. */
public final class BanknoteService {
    public enum DepositResult { DEPOSITED, DUPLICATE, LIMIT_REACHED, SAVE_FAILED, PENDING_RECOVERY }

    /** {@code balance} is the post-deposit balance, or -1 when it could not be read. */
    public record Use(DepositResult result, long value, long balance,
                      jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin coin) {
        public Use(DepositResult result, long value, long balance) { this(result, value, balance, null); }
    }

    private final BalanceRepository balances;
    private final BanknoteRecovery recovery;
    private final Logger logger;
    private final Map<UUID, Integer> lastUseTick = new HashMap<>();

    public BanknoteService(BalanceRepository balances, BanknoteRecovery recovery, Logger logger) {
        this.balances = Objects.requireNonNull(balances);
        this.recovery = Objects.requireNonNull(recovery);
        this.logger = Objects.requireNonNull(logger);
    }

    public void forget(UUID player) {
        lastUseTick.remove(player);
    }

    /** Reads one note's value, ignoring a repeated event for the same player and tick. */
    public Use use(UUID player, ItemStack note, int tick, IntConsumer saveStack) {
        Objects.requireNonNull(player);
        Objects.requireNonNull(saveStack);
        int amount = note.getAmount();
        if (amount < 1) throw new IllegalArgumentException("Empty banknote stack");
        long value = BanknoteFactory.value(note);
        String id = BanknoteFactory.currencyId(note);
        jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin coin;
        if (Objects.equals(lastUseTick.put(player, tick), tick)) return new Use(DepositResult.DUPLICATE, 0, -1);
        try {
            coin = id.equals("G") ? null : balances.wallets().coin(player, id);
            boolean started = coin == null ? recovery.begin(player, Kind.DEPOSIT, value)
                    : recovery.begin(new BanknoteRecovery.Pending(player, Kind.DEPOSIT, value, id, coin.name()));
            if (!started) return new Use(DepositResult.PENDING_RECOVERY, 0, -1);
        } catch (SQLException e) {
            return new Use(DepositResult.SAVE_FAILED, 0, -1);
        }
        try {
            // Save the smaller stack before crediting. Only a definite rejection permits restoration.
            saveStack.accept(amount - 1);
            if (!(coin == null ? balances.deposit(player, value) : balances.wallets().adjust(player, id, value))) {
                saveStack.accept(amount);
                confirm(player);
                return new Use(DepositResult.LIMIT_REACHED, 0, -1);
            }
        } catch (SQLException | RuntimeException e) {
            // The deposit may or may not have committed; the pending entry blocks a retry.
            logger.log(Level.SEVERE, "Banknote deposit outcome is uncertain for " + player + " value " + value, e);
            return new Use(DepositResult.SAVE_FAILED, 0, -1);
        }
        long balance = -1;
        try {
            balance = coin == null ? balances.get(player) : balances.wallets().coin(player, id).balance();
        } catch (SQLException | IllegalArgumentException e) {
            logger.log(Level.WARNING, "Could not read the balance after a banknote deposit for " + player, e);
        }
        return new Use(DepositResult.DEPOSITED, value, balance, coin);
    }

    /** Clears the pending entry after the stack and balance have both been updated. */
    public void confirm(UUID player) {
        Objects.requireNonNull(player);
        try {
            recovery.complete(player);
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Banknote deposit is still pending for " + player, e);
        }
    }
}
