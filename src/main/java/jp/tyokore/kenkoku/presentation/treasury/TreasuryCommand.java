package jp.tyokore.kenkoku.presentation.treasury;

import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.currency.AmountValidator;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public final class TreasuryCommand implements TabExecutor {
    private static final List<String> ACTIONS = List.of("balance", "deposit", "withdraw", "history");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Tokyo"));
    private final Treasury treasury;
    private final CasteRepository memberships;
    private final Logger logger;

    public TreasuryCommand(Treasury treasury, CasteRepository memberships, Logger logger) {
        this.treasury = treasury;
        this.memberships = memberships;
        this.logger = logger;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cプレイヤー専用です。");
            return true;
        }
        if (args.length < 2 || !ACTIONS.contains(args[0])) return false;
        boolean transfer = args[0].equals("deposit") || args[0].equals("withdraw");
        if (args.length != (transfer ? 3 : 2)) return false;
        UUID actor = player.getUniqueId();
        String org = args[1];
        try {
            switch (args[0]) {
                case "balance" -> player.sendMessage("§6国庫 " + org + " の残高は " + treasury.balance(actor, org) + " G です。");
                case "deposit", "withdraw" -> {
                    long amount;
                    try {
                        amount = AmountValidator.parse(args[2]);
                        if (amount == 0) throw new IllegalArgumentException();
                    } catch (IllegalArgumentException invalid) {
                        player.sendMessage("§c金額は1〜" + Long.MAX_VALUE + "の整数で指定してください。");
                        return true;
                    }
                    boolean deposit = args[0].equals("deposit");
                    long balance = treasury.transfer(actor, org, amount, deposit ? Action.DEPOSIT : Action.WITHDRAW);
                    player.sendMessage("§a国庫 " + org + (deposit ? " に " : " から ") + amount
                            + (deposit ? " G 入金" : " G 出金") + "しました。国庫残高は " + balance + " G です。");
                }
                case "history" -> {
                    var entries = player.hasPermission("kenkoku.treasury.investigate")
                            ? treasury.investigate(actor, org) : treasury.history(actor, org);
                    if (entries.isEmpty()) player.sendMessage("§7国庫の入出金履歴はありません。");
                    else player.sendMessage("§6国庫 " + org + " の直近" + entries.size() + "件（日本時間）");
                    for (var entry : entries) {
                        String direction = switch (entry.action()) {
                            case DEPOSIT -> " 入金 ";
                            case CLAIM -> " 領土取得費 ";
                            default -> " 出金 ";
                        };
                        player.sendMessage("§7" + TIME.format(Instant.ofEpochMilli(entry.timestamp()))
                                + direction
                                + entry.amount() + " " + entry.currency() + " " + entry.actor());
                    }
                }
            }
        } catch (IllegalArgumentException invalid) {
            player.sendMessage("§c" + invalid.getMessage());
        } catch (JdbcStore.UncertainTransactionException uncertain) {
            logger.log(Level.SEVERE, "Treasury outcome unknown for " + actor + " " + String.join(" ", args), uncertain);
            player.sendMessage("§c処理結果が未確定です。再実行せず運営に確認してください。");
        } catch (SQLException failure) {
            logger.log(Level.SEVERE, "Treasury operation failed", failure);
            player.sendMessage("§c国庫の処理に失敗しました。運営に連絡してください。");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return List.of();
        if (args.length == 1) return CommandCompletions.filter(ACTIONS, args[0]);
        if (args.length == 2 && ACTIONS.contains(args[0])) {
            try {
                return CommandCompletions.filter(memberships.scopes(player.getUniqueId()), args[1]);
            } catch (SQLException failure) {
                logger.log(Level.WARNING, "Cannot load treasury memberships", failure);
            }
        }
        return List.of();
    }
}
