package jp.tyokore.kenkoku.presentation.trade;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.trade.TradeExecutionCounts;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import jp.tyokore.kenkoku.presentation.trade.event.KenkokuTradeEvent;
import org.bukkit.plugin.PluginManager;

public final class TradeEventDispatcher implements Consumer<TradeRequest> {
    @FunctionalInterface
    public interface Processor {
        Result execute(TradeRequest request) throws SQLException;
    }

    private final Processor processor;
    private final PluginManager plugins;
    private final Logger logger;
    private final TradeRecovery recovery;
    private final TradeExecutionCounts counts;

    public TradeEventDispatcher(Processor processor, PluginManager plugins, Logger logger, TradeRecovery recovery,
            TradeExecutionCounts counts) {
        this.counts = Objects.requireNonNull(counts);
        this.processor = Objects.requireNonNull(processor);
        this.plugins = Objects.requireNonNull(plugins);
        this.logger = Objects.requireNonNull(logger);
        this.recovery = Objects.requireNonNull(recovery);
    }

    @Override
    public void accept(TradeRequest request) {
        run(request);
    }

    /** Runs one trade and returns its outcome for callers that must react to it, such as the Skript GUI. */
    public Result run(TradeRequest request) {
        Result result;
        try {
            if (recovery.isPending(request.player().getUniqueId(), request.tradeId())) {
                result = Result.RECOVERY_PENDING;
            } else {
                result = execute(request);
            }
        } catch (SQLException e) {
            result = report(request, Result.EXECUTION_ERROR, e);
        }
        if (result == Result.SUCCESS) recordSuccess(request.tradeId());
        request.player().sendMessage(message(result));
        plugins.callEvent(new KenkokuTradeEvent(request, result));
        return result;
    }

    private void recordSuccess(int tradeId) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                counts.increment(tradeId);
                return;
            } catch (SQLException | RuntimeException failure) {
                // A lost commit acknowledgement may mean the increment already persisted.
                if (attempt == 1 && !(failure instanceof JdbcStore.UncertainTransactionException)) continue;
                logger.log(Level.SEVERE, "Cannot confirm trade count for trade " + tradeId, failure);
                return;
            }
        }
    }

    private Result execute(TradeRequest request) {
        // Write-ahead: an uncertain outcome may close the store, so the pending row must already be saved.
        try {
            recovery.markPending(request.player().getUniqueId(), request.tradeId(), "PROCESSING");
        } catch (SQLException e) {
            return report(request, Result.EXECUTION_ERROR, e);
        }
        try {
            Result result = Objects.requireNonNull(processor.execute(request));
            if (result != Result.PAYMENT_UNCERTAIN && result != Result.DELIVERY_UNCERTAIN
                    && result != Result.RECOVERY_PENDING) {
                resolvePending(request, null);
            }
            return result;
        } catch (BalanceRepository.SettlementUncertainException
                 | JdbcStore.UncertainTransactionException e) {
            // Keep the write-ahead row; the store may be closed, so do not write through it here.
            return report(request, Result.PAYMENT_UNCERTAIN, e);
        } catch (TradeService.DeliveryException e) {
            markPending(request, Result.DELIVERY_UNCERTAIN, e);
            return report(request, Result.DELIVERY_UNCERTAIN, e);
        } catch (StoredTradeProcessor.MissingDefinition | SQLException e) {
            resolvePending(request, e);
            return report(request, Result.EXECUTION_ERROR, e);
        } catch (RuntimeException e) {
            // An unexpected processor failure may come after settlement. Keep the write-ahead row.
            return report(request, Result.PAYMENT_UNCERTAIN, e);
        }
    }

    /** The chat text for one trade outcome. */
    public static String message(Result result) {
        return switch (result) {
            case SUCCESS -> "§a取引が成立しました。";
            case INSUFFICIENT_BALANCE -> GameError.format("残高が不足しています。");
            case INSUFFICIENT_ITEMS -> GameError.format("必要なアイテムが不足しています。");
            case BALANCE_REJECTED -> GameError.format("残高の上限超過などで決済できませんでした。");
            case INVENTORY_CHANGED -> GameError.format("インベントリが変わったため取引をキャンセルしました。画面を開き直してください。");
            case QUEST_LIMIT_REACHED -> GameError.format("このクエストの回数上限に達しています。");
            case EXECUTION_ERROR -> GameError.format("取引の処理中にエラーが発生しました。運営に連絡してください。");
            case PAYMENT_UNCERTAIN -> GameError.format("決済の結果が不明です。取引を繰り返さず運営に連絡してください。");
            case DELIVERY_UNCERTAIN -> GameError.format("決済は完了しましたが、報酬の受け渡しが不明です。運営に連絡してください。");
            case RECOVERY_PENDING -> GameError.format("この取引は前回の処理結果が未確定のため保留中です。運営に連絡してください。");
        };
    }

    private void resolvePending(TradeRequest request, Exception failure) {
        try {
            recovery.resolve(request.player().getUniqueId(), request.tradeId());
        } catch (SQLException e) {
            if (failure != null) failure.addSuppressed(e);
            logger.log(Level.SEVERE, "Failed to resolve pending trade " + request.tradeId()
                    + " for " + request.player().getUniqueId() + "; it stays pending", e);
        }
    }

    private void markPending(TradeRequest request, Result result, Exception failure) {
        try {
            recovery.markPending(request.player().getUniqueId(), request.tradeId(), result.name());
        } catch (SQLException e) {
            failure.addSuppressed(e);
            logger.log(Level.SEVERE, "Failed to record pending trade " + request.tradeId()
                    + " for " + request.player().getUniqueId(), e);
        }
    }

    private Result report(TradeRequest request, Result result, Exception failure) {
        logger.log(Level.SEVERE, "Trade " + request.tradeId() + " for " + request.player().getUniqueId()
                + " ended with " + result, failure);
        return result;
    }
}
