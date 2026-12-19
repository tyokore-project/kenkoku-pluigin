package jp.tyokore.kenkoku.application.currency;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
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
    public record Use(DepositResult result, long value, long balance) {}

    private final BalanceRepository balances;
    private final BanknoteRecovery recovery;
    private final Logger logger;
    private final Map<UUID, Integer> lastUseTick = new HashMap<>();

    public BanknoteService(BalanceRepository balances, BanknoteRecovery recovery, Logger logger) {
        this.balances = Objects.requireNonNull(balances);
        this.recovery = Objects.requireNonNull(recovery);
        this.logger = Objects.requireNonNull(logger);
    }

    /** Reads one note's value, ignoring a repeated event for the same player and tick. */
    public Use use(UUID player, ItemStack note, int tick) {
        Objects.requireNonNull(player);
        long value = BanknoteFactory.value(note);
        if (Objects.equals(lastUseTick.put(player, tick), tick)) return new Use(DepositResult.DUPLICATE, 0, -1);
        try {
            if (!recovery.begin(player, Kind.DEPOSIT, value)) return new Use(DepositResult.PENDING_RECOVERY, 0, -1);
        } catch (SQLException e) {
            return new Use(DepositResult.SAVE_FAILED, 0, -1);
        }
        try {
            if (!balances.deposit(player, value)) {
                confirm(player);
                return new Use(DepositResult.LIMIT_REACHED, 0, -1);
            }
        } catch (SQLException e) {
            // The deposit may or may not have committed; the pending entry blocks a retry.
            logger.log(Level.SEVERE, "Banknote deposit outcome is uncertain for " + player + " value " + value, e);
            return new Use(DepositResult.SAVE_FAILED, 0, -1);
        }
        long balance = -1;
        try {
            balance = balances.get(player);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Could not read the balance after a banknote deposit for " + player, e);
        }
        return new Use(DepositResult.DEPOSITED, value, balance);
    }

    /** Clears the pending entry after the deposited banknote was removed from the inventory. */
    public void confirm(UUID player) {
        Objects.requireNonNull(player);
        try {
            recovery.complete(player);
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Banknote deposit is still pending for " + player, e);
        }
    }
}
