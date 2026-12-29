package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.application.currency.BalanceService;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;

public final class BalanceAdminCommand implements CommandExecutor, TabCompleter {
    private final BalanceRepository balances;
    private final BalanceService service;
    private final CurrencySettings currency;
    private final Logger logger;

    public BalanceAdminCommand(BalanceRepository balances, BalanceService service, CurrencySettings currency, Logger logger) {
        this.balances = balances;
        this.service = service;
        this.currency = currency;
        this.logger = logger;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("kenkoku.balance.admin")) return List.of();
        return switch (args.length) {
            case 1 -> CommandCompletions.filter(List.of("get", "set", "add", "take"), args[0]);
            case 2 -> List.of("get", "set", "add", "take").contains(args[0]) ? CommandCompletions.onlinePlayers(sender, args[1]) : List.of();
            default -> List.of();
        };
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("kenkoku.balance.admin")) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length < 2) throw new IllegalArgumentException();
            UUID player;
            try {
                player = PlayerTargets.uuid(sender, args[1]);
            } catch (IllegalArgumentException e) {
                sender.sendMessage(GameError.format(e.getMessage()));
                return true;
            }
            if (args[0].equals("get")) {
                if (args.length != 2) throw new IllegalArgumentException();
                sender.sendMessage("§a=== 残高 ===");
                sender.sendMessage("§7" + PlayerTargets.displayName(player) + ": §a" + currency.display(balances.get(player)));
                return true;
            }
            if (args.length != 3) throw new IllegalArgumentException();
            long amount = AmountValidator.parse(args[2]);
            boolean updated;
            switch (args[0]) {
                case "set" -> { balances.set(player, amount); updated = true; }
                case "add" -> updated = service.deposit(player, amount);
                case "take" -> updated = service.withdraw(player, amount);
                default -> throw new IllegalArgumentException();
            }
            sender.sendMessage(updated ? "§a残高を更新しました。" : GameError.format("残高不足または残高上限のため更新できません。"));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(GameError.usage("/kbalance <get|set|add|take> <プレイヤー> [金額]"));
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Balance administration failed", e);
            sender.sendMessage(GameError.format("残高の保存・取得に失敗しました。"));
        }
        return true;
    }
}
