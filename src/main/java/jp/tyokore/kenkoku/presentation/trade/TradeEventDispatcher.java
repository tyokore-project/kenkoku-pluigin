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
        plugins.callEvent(new KenkokuTradeEvent(request, result));
    }

    private Result report(TradeRequest request, Result result, Exception failure) {
        logger.log(Level.SEVERE, "Trade " + request.tradeId() + " for " + request.player().getUniqueId()
                + " ended with " + result, failure);
        return result;
    }
}
