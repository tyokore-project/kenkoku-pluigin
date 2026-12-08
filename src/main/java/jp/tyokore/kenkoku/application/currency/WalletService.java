package jp.tyokore.kenkoku.application.currency;

import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import org.bukkit.entity.Player;

/** Withdraws the selected wallet amount as one banknote. NPC settlement does not need a wallet. */
public final class WalletService {
    public enum WithdrawResult { WITHDRAWN, INSUFFICIENT_BALANCE, SAVE_FAILED }

    private final BalanceRepository balances;
    private final BanknoteFactory notes;

    public WalletService(BalanceRepository balances, BanknoteFactory notes) {
        this.balances = balances;
        this.notes = notes;
    }

    public WithdrawResult withdraw(Player player, long amount) {
        if (amount <= 0) throw new IllegalArgumentException("Amount must be positive");
        var note = notes.create(amount);
        try {
            if (!balances.withdraw(player.getUniqueId(), amount)) return WithdrawResult.INSUFFICIENT_BALANCE;
        } catch (SQLException e) {
            return WithdrawResult.SAVE_FAILED;
        }
        ItemDelivery.give(player, note);
        return WithdrawResult.WITHDRAWN;
    }
}
