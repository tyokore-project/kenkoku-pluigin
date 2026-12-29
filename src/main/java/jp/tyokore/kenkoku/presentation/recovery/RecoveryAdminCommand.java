package jp.tyokore.kenkoku.presentation.recovery;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/**
 * Lists and manually clears pending trade/banknote outcomes left by a crash.
 * Clearing only removes the guard; it never re-runs settlement or refunds,
 * so operators must reconcile the outcome before clearing an entry.
 */
public final class RecoveryAdminCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.recovery.admin";

    private static final String USAGE = "/krecovery list [ページ]"
            + " | /krecovery trade <プレイヤー> <取引ID> [--reason 理由...]"
            + " | /krecovery banknote <プレイヤー> <DEPOSIT|WITHDRAWAL> <金額> [--reason 理由...]";

    private final TradeRecovery trades;
    private final BanknoteRecovery notes;
    private final Logger logger;
    private final String commonName;

    public RecoveryAdminCommand(TradeRecovery trades, BanknoteRecovery notes, Logger logger, String commonName) {
        this.commonName = commonName;
        this.trades = trades;
        this.notes = notes;
        this.logger = logger;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        try {
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(List.of("list", "trade", "banknote"), args[0]);
                case 2 -> List.of("trade", "banknote").contains(args[0]) ? CommandCompletions.onlinePlayers(sender, args[1]) : List.of();
                case 3 -> args[0].equals("trade") ? tradeIds(sender, args[1], args[2])
                        : args[0].equals("banknote") ? banknoteKinds(sender, args[1], args[2]) : List.of();
                case 4 -> args[0].equals("banknote") ? banknoteValues(sender, args[1], args[2], args[3])
                        : args[0].equals("trade") ? CommandCompletions.filter(List.of("--reason"), args[3]) : List.of();
                case 5 -> args[0].equals("banknote") ? CommandCompletions.filter(List.of("--reason"), args[4]) : List.of();
                default -> List.of();
            };
        } catch (IllegalArgumentException | SQLException e) {
            return List.of();
        }
    }

    private List<String> tradeIds(CommandSender sender, String playerArg, String prefix) throws SQLException {
        UUID player = PlayerTargets.onlineUuid(sender, playerArg);
        return CommandCompletions.filter(trades.pendingIds(player).stream().map(String::valueOf).toList(), prefix);
    }

    private List<String> banknoteKinds(CommandSender sender, String playerArg, String prefix) throws SQLException {
        UUID player = PlayerTargets.onlineUuid(sender, playerArg);
        return CommandCompletions.filter(notes.pending(player).stream().map(n -> n.kind().name()).toList(), prefix);
    }

    private List<String> banknoteValues(CommandSender sender, String playerArg, String kindArg, String prefix) throws SQLException {
        UUID player = PlayerTargets.onlineUuid(sender, playerArg);
        return CommandCompletions.filter(notes.pending(player).stream().filter(n -> n.kind().name().equals(kindArg))
                .map(n -> String.valueOf(n.value())).toList(), prefix);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length == 0) throw new IllegalArgumentException();
            switch (args[0]) {
                case "list" -> {
                    if (args.length > 2) throw new IllegalArgumentException();
                    list(sender, args.length == 1 ? "1" : args[1]);
                }
                case "trade" -> {
                    String reason = reason(args, 3);
                    UUID player;
                    try {
                        player = PlayerTargets.uuid(sender, args[1]);
                    } catch (IllegalArgumentException e) {
                        sender.sendMessage(GameError.format(e.getMessage()));
                        return true;
                    }
                    resolveTrade(sender, player, Integer.parseInt(args[2]), reason);
                }
                case "banknote" -> {
                    String reason = reason(args, 4);
                    UUID player;
                    try {
                        player = PlayerTargets.uuid(sender, args[1]);
                    } catch (IllegalArgumentException e) {
                        sender.sendMessage(GameError.format(e.getMessage()));
                        return true;
                    }
                    resolveBanknote(sender, player,
                            BanknoteRecovery.Kind.valueOf(args[2]), Long.parseLong(args[3]), reason);
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage(GameError.usage(USAGE));
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Recovery administration failed", e);
            sender.sendMessage(GameError.format("保留の取得・解除に失敗しました。"));
        }
        return true;
    }

    private void list(CommandSender sender, String page) throws SQLException {
        var pendingTrades = trades.pending();
        var pendingNotes = notes.all();
        var rows = new ArrayList<String>();
        for (var pending : pendingTrades) {
            rows.add(PlayerTargets.displayName(pending.player()) + " §7取引 ID: §e" + pending.tradeId()
                    + " §7理由: §e" + pending.reason());
        }
        for (var pending : pendingNotes) {
            rows.add(PlayerTargets.displayName(pending.player()) + " §7紙幣 種別: §e" + pending.kind()
                    + " §7金額: §e" + pending.value() + " §7通貨: §e" + ("G".equals(pending.currencyId()) ? commonName : pending.currencyName()));
        }
        rows.sort(String::compareTo);
        jp.tyokore.kenkoku.presentation.command.CommandList.page(sender, "取引・紙幣の復旧待ち", rows, page, "/krecovery list [ページ]");
    }

    private static String reason(String[] args, int start) {
        if (args.length == start) return "未指定";
        if (args.length <= start + 1 || !args[start].equals("--reason")) throw new IllegalArgumentException();
        String reason = String.join(" ", java.util.Arrays.copyOfRange(args, start + 1, args.length)).strip();
        if (reason.isEmpty() || reason.length() > 200 || reason.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException();
        }
        return reason;
    }

    private void resolveTrade(CommandSender sender, UUID player, int tradeId, String reason) throws SQLException {
        if (!trades.isPending(player, tradeId)) {
            sender.sendMessage(GameError.format("該当する保留はありません。取引: " + PlayerTargets.displayName(player) + " trade=" + tradeId));
            return;
        }
        trades.resolve(player, tradeId);
        logger.info("Recovery resolved by " + sender.getName()
                + ": trade player=" + player + " tradeId=" + tradeId + " at " + Instant.now() + " reason=" + reason);
        sender.sendMessage("§a保留を解除しました。取引: " + PlayerTargets.displayName(player) + " trade=" + tradeId);
    }

    private void resolveBanknote(CommandSender sender, UUID player, BanknoteRecovery.Kind kind, long value, String reason)
            throws SQLException {
        var pending = notes.pending(player);
        if (pending.isEmpty() || pending.get().kind() != kind || pending.get().value() != value) {
            sender.sendMessage(GameError.format("該当する保留はありません。紙幣: " + PlayerTargets.displayName(player)
                    + " kind=" + kind + " value=" + value));
            return;
        }
        notes.complete(player);
        logger.info("Recovery resolved by " + sender.getName()
                + ": banknote player=" + player + " kind=" + kind + " value=" + value + " currency=" + pending.get().currencyId() + " at " + Instant.now() + " reason=" + reason);
        sender.sendMessage("§a保留を解除しました。紙幣: " + PlayerTargets.displayName(player) + " kind=" + kind + " value=" + value);
    }
}
