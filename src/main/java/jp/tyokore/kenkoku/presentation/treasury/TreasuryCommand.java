package jp.tyokore.kenkoku.presentation.treasury;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.presentation.command.ScopeNames;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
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
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        if (args.length < 2 || !ACTIONS.contains(args[0])) return false;
        boolean transfer = args[0].equals("deposit") || args[0].equals("withdraw");
        if (args.length < (transfer ? 3 : 2)) return false;
        UUID actor = player.getUniqueId();
        String input = ScopeNames.join(args, 1, args.length - (transfer ? 1 : 0));
        try {
            var visible = memberships.targets(actor);
            boolean investigate = args[0].equals("history") && player.hasPermission("kenkoku.treasury.investigate");
            var options = ScopeNames.labels(visible);
            if (investigate && !ScopeNames.legacy(input)) {
                String name = input.replaceFirst("^(国|組織):", "");
                var matches = memberships.namedForInvestigation(name);
                if (input.startsWith("組織:") && name.matches(".*#[0-9a-fA-F]{8}")) {
                    var candidates = new java.util.LinkedHashSet<>(matches);
                    candidates.addAll(memberships.namedForInvestigation(name.substring(0, name.length() - 9)));
                    matches = List.copyOf(candidates);
                }
                if (!matches.isEmpty()) {
                    options = ScopeNames.labels(matches);
                    if (options.stream().noneMatch(t -> t.name().equalsIgnoreCase(input))) {
                        player.sendMessage(GameError.format("同名の候補があります。対象を選び直してください。"));
                        for (var option : options) player.sendMessage("§7- /treasury history " + option.name());
                        return true;
                    }
                }
            }
            var target = ScopeNames.resolve(options, input);
            String org = target.id();
            switch (args[0]) {
                case "balance" -> player.sendMessage("§6国庫 " + target.name() + " の残高は " + treasury.balance(actor, org) + " G です。");
                case "deposit", "withdraw" -> {
                    long amount;
                    try {
                        amount = AmountValidator.parse(args[args.length - 1]);
                        if (amount == 0) throw new IllegalArgumentException();
                    } catch (IllegalArgumentException invalid) {
                        player.sendMessage(GameError.format("金額は1〜" + Long.MAX_VALUE + "の整数で指定してください。"));
                        return true;
                    }
                    boolean deposit = args[0].equals("deposit");
                    long balance = treasury.transfer(actor, org, amount, deposit ? Action.DEPOSIT : Action.WITHDRAW);
                    player.sendMessage("§a国庫 " + target.name() + (deposit ? " に " : " から ") + amount
                            + (deposit ? " G 入金" : " G 出金") + "しました。国庫残高は " + balance + " G です。");
                }
                case "history" -> {
                    var entries = investigate
                            ? treasury.investigate(actor, org) : treasury.history(actor, org);
                    if (entries.isEmpty()) player.sendMessage("§7国庫の入出金履歴はありません。");
                    else player.sendMessage("§6国庫 " + target.name() + " の履歴（直近10件まで・日本時間）");
                    for (var entry : entries) {
                        String direction = switch (entry.action()) {
                            case DEPOSIT -> " 入金 ";
                            case CLAIM -> " 領土取得費 ";
                            case FARE -> " 運賃 ";
                            case RES_DEP -> " 準備金預入 ";
                            case RES_WD -> " 準備金引出 ";
                            default -> " 出金 ";
                        };
                        player.sendMessage("§7- " + TIME.format(Instant.ofEpochMilli(entry.timestamp()))
                                + direction
                                + entry.amount() + " " + entry.currency() + " " + PlayerTargets.displayName(entry.actor()));
                    }
                }
            }
        } catch (IllegalArgumentException invalid) {
            player.sendMessage(GameError.format(invalid.getMessage()));
        } catch (JdbcStore.UncertainTransactionException uncertain) {
            logger.log(Level.SEVERE, "Treasury outcome unknown for " + actor + " " + String.join(" ", args), uncertain);
            player.sendMessage(GameError.format("処理結果が未確定です。再実行せず運営に確認してください。"));
        } catch (SQLException failure) {
            logger.log(Level.SEVERE, "Treasury operation failed", failure);
            player.sendMessage(GameError.format("国庫の処理に失敗しました。運営に連絡してください。"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) return List.of();
        if (args.length == 1) return CommandCompletions.filter(ACTIONS, args[0]);
        if (args.length >= 2 && ACTIONS.contains(args[0])) {
            try {
                var targets = ScopeNames.labels(memberships.targets(player.getUniqueId()));
                if (args[0].equals("withdraw")) targets = targets.stream().filter(t -> t.manager()).toList();
                return ScopeNames.complete(targets, args, 1);
            } catch (SQLException failure) {
                logger.log(Level.WARNING, "Cannot load treasury memberships", failure);
            }
        }
        return List.of();
    }
}
