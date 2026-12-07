package jp.tyokore.kenkoku.presentation.currency;

import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.application.currency.BalanceService;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;

public final class BalanceAdminCommand implements CommandExecutor {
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
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("kenkoku.balance.admin")) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            if (args.length < 2) throw new IllegalArgumentException();
            UUID player = UUID.fromString(args[1]);
            if (args[0].equals("get")) {
                if (args.length != 2) throw new IllegalArgumentException();
                sender.sendMessage(player + ": " + currency.display(balances.get(player)));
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
            sender.sendMessage(updated ? "§a残高を更新しました。" : "§c残高不足または残高上限のため更新できません。");
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c使い方: /kbalance <get|set|add|take> <UUID> [金額]");
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Balance administration failed", e);
            sender.sendMessage("§c残高の保存・取得に失敗しました。");
        }
        return true;
    }
}
