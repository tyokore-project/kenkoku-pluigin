package jp.tyokore.kenkoku.application.currency;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import java.util.Objects;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery.Kind;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import org.bukkit.entity.Player;

/** Withdraws the selected wallet amount as one banknote. NPC settlement does not need a wallet. */
public final class WalletService {
    public enum WithdrawResult { WITHDRAWN, INSUFFICIENT_BALANCE, SAVE_FAILED, DELIVERY_FAILED, PENDING_RECOVERY }

    private final BalanceRepository balances;
    private final BanknoteFactory notes;
    private final BanknoteRecovery recovery;
    private final Logger logger;

    public WalletService(BalanceRepository balances, BanknoteFactory notes, BanknoteRecovery recovery, Logger logger) {
        this.balances = Objects.requireNonNull(balances);
        this.notes = Objects.requireNonNull(notes);
        this.recovery = Objects.requireNonNull(recovery);
        this.logger = Objects.requireNonNull(logger);
    }

    public WithdrawResult withdraw(Player player, long amount) {
        return withdraw(player, amount, null);
    }

    public WithdrawResult withdraw(Player player, long amount, Coin coin) {
        if (amount <= 0) throw new IllegalArgumentException("Amount must be positive");
        UUID playerId = player.getUniqueId();
        boolean common = coin == null || coin.org() == null;
        var note = common ? notes.create(amount) : notes.create(amount, coin);
        try {
            boolean started = common ? recovery.begin(playerId, Kind.WITHDRAWAL, amount)
                    : recovery.begin(new BanknoteRecovery.Pending(playerId, Kind.WITHDRAWAL, amount, coin.id(), coin.name()));
            if (!started) return WithdrawResult.PENDING_RECOVERY;
        } catch (SQLException e) {
            return WithdrawResult.SAVE_FAILED;
        }
        try {
            if (!(common ? balances.withdraw(playerId, amount) : balances.wallets().adjust(playerId, coin.id(), -amount))) {
                complete(playerId);
                return WithdrawResult.INSUFFICIENT_BALANCE;
            }
        } catch (SQLException e) {
            // The withdrawal may or may not have committed; the pending entry blocks a retry.
            logger.log(Level.SEVERE, "Banknote withdrawal outcome is uncertain for " + playerId
                    + " amount " + amount + "; pending reconciliation", e);
            return WithdrawResult.SAVE_FAILED;
        }
        try {
            ItemDelivery.give(player, note);
        } catch (RuntimeException e) {
            return refund(playerId, amount, common ? null : coin, e);
        }
        complete(playerId);
        return WithdrawResult.WITHDRAWN;
    }

    private WithdrawResult refund(UUID playerId, long amount, Coin coin, RuntimeException deliveryFailure) {
        try {
            if (!(coin == null ? balances.deposit(playerId, amount) : balances.wallets().adjust(playerId, coin.id(), amount))) {
                throw new SQLException("Refund was rejected by the balance limit");
            }
            complete(playerId);
            logger.log(Level.SEVERE, "Banknote delivery failed for " + playerId
                    + "; withdrew " + amount + " and refunded the balance", deliveryFailure);
        } catch (SQLException | RuntimeException refundFailure) {
            deliveryFailure.addSuppressed(refundFailure);
            logger.log(Level.SEVERE, "Banknote delivery failed for " + playerId
                    + " and refunding " + amount + " failed; pending reconciliation", deliveryFailure);
        }
        return WithdrawResult.DELIVERY_FAILED;
    }

    private void complete(UUID playerId) {
        try {
            recovery.complete(playerId);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Failed to clear banknote recovery for " + playerId, e);
        }
    }
}
