package jp.tyokore.kenkoku.application.trade;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.item.ItemDelivery;
import jp.tyokore.kenkoku.infrastructure.trade.TradeInventory;

public final class TradeService {
    public enum Result {
        SUCCESS, INSUFFICIENT_BALANCE, INSUFFICIENT_ITEMS, BALANCE_REJECTED, INVENTORY_CHANGED,
        QUEST_LIMIT_REACHED, EXECUTION_ERROR, PAYMENT_UNCERTAIN, DELIVERY_UNCERTAIN, RECOVERY_PENDING
    }

    public static final class DeliveryException extends IllegalStateException {
        private DeliveryException(RuntimeException cause) {
            super("Trade payment committed; reward delivery is uncertain and must not be retried blindly", cause);
        }
    }

    private final BalanceRepository balances;

    public TradeService(BalanceRepository balances) {
        this.balances = Objects.requireNonNull(balances);
    }

    public boolean settleCurrency(UUID player, long cost, long reward) throws SQLException {
        return balances.settle(player, cost, reward);
    }

    public Result execute(Player player, TradeTerms terms, long currencyReward, List<ItemStack> rewards) throws SQLException {
        return execute(player, terms, currencyReward, rewards, 0, 0);
    }

    public Result executeQuest(TradeRequest request, int limit, TradeTerms terms, long currencyReward, List<ItemStack> rewards)
            throws SQLException {
        if (limit <= 0) throw new IllegalArgumentException("Quest limit must be positive");
        return execute(request.player(), terms, currencyReward, rewards, request.tradeId(), limit);
    }

    private Result execute(Player player, TradeTerms terms, long currencyReward, List<ItemStack> rewards, int questId, int limit)
            throws SQLException {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Trades must execute on the server thread");
        Objects.requireNonNull(player);
        Objects.requireNonNull(terms);
        AmountValidator.requireNonNegative(currencyReward);
        var preparedRewards = new ArrayList<ItemStack>();
        for (ItemStack reward : rewards) {
            ItemStack copy = Objects.requireNonNull(reward).clone();
            if (copy.getAmount() <= 0 || copy.getType().isAir()) throw new IllegalArgumentException("Reward must be a non-empty item");
            preparedRewards.add(copy);
        }
        UUID playerId = player.getUniqueId();
        if (questId != 0 && balances.questCount(playerId, questId) >= limit) return Result.QUEST_LIMIT_REACHED;
        var prepared = TradeInventory.prepare(player.getInventory(), terms.items());
        if (prepared.isEmpty()) return Result.INSUFFICIENT_ITEMS;
        var plan = prepared.get();
        var validation = TradeValidator.validate(terms, balances.get(playerId), plan.available());
        if (validation == TradeValidator.Result.INSUFFICIENT_BALANCE) return Result.INSUFFICIENT_BALANCE;
        if (validation == TradeValidator.Result.INSUFFICIENT_ITEMS) return Result.INSUFFICIENT_ITEMS;
        if (!plan.apply()) return Result.INVENTORY_CHANGED;
        Result settlement;
        try {
            settlement = settle(playerId, terms.currencyCost(), currencyReward, questId, limit);
        } catch (BalanceRepository.SettlementUncertainException failure) {
            // The database may have committed; restoring payment could create value.
            throw failure;
        } catch (SQLException | RuntimeException | Error failure) {
            try { plan.rollback(); }
            catch (RuntimeException | Error recovery) { failure.addSuppressed(recovery); }
            throw failure;
        }
        if (settlement != Result.SUCCESS) {
            plan.rollback();
            return settlement;
        }
        // A delivery exception after payment may follow partial delivery; do not refund or repeat it automatically.
        try {
            for (ItemStack reward : preparedRewards) ItemDelivery.give(player, reward);
        } catch (RuntimeException failure) {
            throw new DeliveryException(failure);
        }
        return Result.SUCCESS;
    }
    private Result settle(UUID player, long cost, long reward, int questId, int limit) throws SQLException {
        if (questId == 0) return settleCurrency(player, cost, reward) ? Result.SUCCESS : Result.BALANCE_REJECTED;
        return switch (balances.settleQuest(player, questId, limit, cost, reward)) {
            case SETTLED -> Result.SUCCESS;
            case BALANCE_REJECTED -> Result.BALANCE_REJECTED;
            case LIMIT_REACHED -> Result.QUEST_LIMIT_REACHED;
        };
    }

}
