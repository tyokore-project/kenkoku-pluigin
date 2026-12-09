package jp.tyokore.kenkoku.presentation.trade;

import java.sql.SQLException;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.application.trade.TradeService.Result;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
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

    public TradeEventDispatcher(Processor processor, PluginManager plugins, Logger logger) {
        this.processor = Objects.requireNonNull(processor);
        this.plugins = Objects.requireNonNull(plugins);
        this.logger = Objects.requireNonNull(logger);
    }

    @Override
    public void accept(TradeRequest request) {
        Result result;
        try {
            result = Objects.requireNonNull(processor.execute(request));
        } catch (BalanceRepository.SettlementUncertainException e) {
            result = report(request, Result.PAYMENT_UNCERTAIN, e);
        } catch (TradeService.DeliveryException e) {
            result = report(request, Result.DELIVERY_UNCERTAIN, e);
        } catch (SQLException | RuntimeException e) {
            result = report(request, Result.EXECUTION_ERROR, e);
        }
        request.player().sendMessage(message(result));
        plugins.callEvent(new KenkokuTradeEvent(request, result));
    }

    /** The chat text for one trade outcome. */
    public static String message(Result result) {
        return switch (result) {
            case SUCCESS -> "§a取引が成立しました。";
            case INSUFFICIENT_BALANCE -> "§c残高が不足しています。";
            case INSUFFICIENT_ITEMS -> "§c必要なアイテムが不足しています。";
            case BALANCE_REJECTED -> "§c残高の上限超過などで決済できませんでした。";
            case INVENTORY_CHANGED -> "§cインベントリが変わったため取引を中止しました。画面を開き直してください。";
            case QUEST_LIMIT_REACHED -> "§cこのクエストの回数上限に達しています。";
            case EXECUTION_ERROR -> "§c取引の処理中にエラーが発生しました。運営に連絡してください。";
            case PAYMENT_UNCERTAIN -> "§c決済の結果が不明です。取引を繰り返さず運営に連絡してください。";
            case DELIVERY_UNCERTAIN -> "§c決済は完了しましたが、報酬の受け渡しが不明です。運営に連絡してください。";
        };
    }

    private Result report(TradeRequest request, Result result, Exception failure) {
        logger.log(Level.SEVERE, "Trade " + request.tradeId() + " for " + request.player().getUniqueId()
                + " ended with " + result, failure);
        return result;
    }
}
