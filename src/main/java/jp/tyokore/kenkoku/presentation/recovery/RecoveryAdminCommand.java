package jp.tyokore.kenkoku.presentation.recovery;

import java.sql.SQLException;
import java.time.Instant;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/**
 * Lists and manually clears pending trade/banknote outcomes left by a crash.
 * Clearing only removes the guard; it never re-runs settlement or refunds,
 * so operators must reconcile the outcome before clearing an entry.
 */
public final class RecoveryAdminCommand implements CommandExecutor {
    public static final String PERMISSION = "kenkoku.recovery.admin";

    private static final String USAGE = "使い方: /krecovery list"
            + " | /krecovery trade <UUID> <取引ID>"
            + " | /krecovery banknote <UUID> <DEPOSIT|WITHDRAWAL> <金額>";

    private final TradeRecovery trades;
    private final BanknoteRecovery notes;
    private final Logger logger;

    public RecoveryAdminCommand(TradeRecovery trades, BanknoteRecovery notes, Logger logger) {
        this.trades = trades;
        this.notes = notes;
        this.logger = logger;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            if (args.length == 0) throw new IllegalArgumentException();
            switch (args[0]) {
                case "list" -> {
                    if (args.length != 1) throw new IllegalArgumentException();
                    list(sender);
                }
                case "trade" -> {
                    if (args.length != 3) throw new IllegalArgumentException();
                    resolveTrade(sender, UUID.fromString(args[1]), Integer.parseInt(args[2]));
                }
                case "banknote" -> {
                    if (args.length != 4) throw new IllegalArgumentException();
                    resolveBanknote(sender, UUID.fromString(args[1]),
                            BanknoteRecovery.Kind.valueOf(args[2]), Long.parseLong(args[3]));
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + USAGE);
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Recovery administration failed", e);
            sender.sendMessage("§c保留の取得・解除に失敗しました。");
        }
        return true;
    }

    private void list(CommandSender sender) throws SQLException {
        var pendingTrades = trades.pending();
        var pendingNotes = notes.all();
        if (pendingTrades.isEmpty() && pendingNotes.isEmpty()) {
            sender.sendMessage("§a保留はありません。");
            return;
        }
        sender.sendMessage("§e保留: 取引 " + pendingTrades.size() + "件、紙幣 " + pendingNotes.size() + "件");
        for (var pending : pendingTrades) {
            sender.sendMessage("取引: " + pending.player() + " trade=" + pending.tradeId()
                    + " reason=" + pending.reason());
        }
        for (var pending : pendingNotes) {
            sender.sendMessage("紙幣: " + pending.player() + " kind=" + pending.kind()
                    + " value=" + pending.value());
        }
    }

    private void resolveTrade(CommandSender sender, UUID player, int tradeId) throws SQLException {
        if (!trades.isPending(player, tradeId)) {
            sender.sendMessage("§c該当する保留はありません。取引: " + player + " trade=" + tradeId);
            return;
        }
        trades.resolve(player, tradeId);
        logger.info("Recovery resolved by " + sender.getName()
                + ": trade player=" + player + " tradeId=" + tradeId + " at " + Instant.now());
        sender.sendMessage("§a保留を解除しました。取引: " + player + " trade=" + tradeId);
    }

    private void resolveBanknote(CommandSender sender, UUID player, BanknoteRecovery.Kind kind, long value)
            throws SQLException {
        var pending = notes.pending(player);
        if (pending.isEmpty() || pending.get().kind() != kind || pending.get().value() != value) {
            sender.sendMessage("§c該当する保留はありません。紙幣: " + player
                    + " kind=" + kind + " value=" + value);
            return;
        }
        notes.complete(player);
        logger.info("Recovery resolved by " + sender.getName()
                + ": banknote player=" + player + " kind=" + kind + " value=" + value + " at " + Instant.now());
        sender.sendMessage("§a保留を解除しました。紙幣: " + player + " kind=" + kind + " value=" + value);
    }
}
