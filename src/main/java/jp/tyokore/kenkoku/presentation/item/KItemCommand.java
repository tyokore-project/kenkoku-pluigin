package jp.tyokore.kenkoku.presentation.item;

import jp.tyokore.kenkoku.presentation.command.GameError;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import jp.tyokore.kenkoku.domain.item.ReservedItemIdentifiers;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationItem;
import jp.tyokore.kenkoku.infrastructure.country.CountryManagementItem;
import jp.tyokore.kenkoku.infrastructure.country.GuestInvitationItem;
import jp.tyokore.kenkoku.infrastructure.country.TerritoryClaimItem;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import jp.tyokore.kenkoku.infrastructure.point.PointRegistrationItem;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnEggListener;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * /kitem give: original items by identifier, plus the plugin's own wallet,
 * banknote, NPC spawn egg, invitation, country management book and trade ticket.
 */
public final class KItemCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = OriginalItemGiveCommand.PERMISSION;

    private final OriginalItemGiveCommand give;
    private final BanknoteFactory notes;

    private final NpcDefinitionRepository definitions;

    public KItemCommand(OriginalItemGiveCommand give, BanknoteFactory notes) {
        this(give, notes, null);
    }

    public KItemCommand(OriginalItemGiveCommand give, BanknoteFactory notes, NpcDefinitionRepository definitions) {
        this.definitions = definitions;
        this.give = give;
        this.notes = notes;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        if (args.length == 1) return CommandCompletions.filter(List.of("give"), args[0]);
        if (args.length < 2 || !args[0].equals("give")) return List.of();
        if (args.length == 4 && args[2].equals("spawn_egg") && definitions != null) {
            try {
                return CommandCompletions.filter(definitions.npcIds().stream().map(String::valueOf).toList(), args[3]);
            } catch (java.sql.SQLException unavailable) {
                return List.of();
            }
        }
        var candidates = new ArrayList<>(give.onTabComplete(sender, command, label,
                Arrays.copyOfRange(args, 1, args.length)));
        if (args.length == 3) candidates.addAll(CommandCompletions.filter(ReservedItemIdentifiers.ALL, args[2]));
        return candidates;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length < 3 || !args[0].equals("give")) throw new IllegalArgumentException();
            switch (args[2]) {
                case "wallet" -> {
                    if (args.length > 3) throw new IllegalArgumentException("wallet には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "wallet", WalletFactory.create());
                }
                case "country_invitation" -> {
                    if (args.length > 3) throw new IllegalArgumentException("country_invitation には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "country_invitation",
                            CountryInvitationItem.create());
                }
                case "country_management" -> {
                    if (args.length > 3) throw new IllegalArgumentException("country_management には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "country_management",
                            CountryManagementItem.create());
                }
                case "territory_claim" -> {
                    if (args.length > 3) throw new IllegalArgumentException("territory_claim には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "territory_claim",
                            TerritoryClaimItem.create());
                }
                case "guest_invitation" -> {
                    if (args.length > 3) throw new IllegalArgumentException("guest_invitation には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "guest_invitation",
                            GuestInvitationItem.create());
                }
                case "trade_ticket" -> {
                    if (args.length > 3) throw new IllegalArgumentException("trade_ticket には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "trade_ticket", TradeTicket.create());
                }
                case "point_register" -> {
                    if (args.length > 3) throw new IllegalArgumentException("point_register には値を指定できません。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "point_register",
                            PointRegistrationItem.create());
                }
                case "banknote" -> {
                    if (args.length != 4) throw new IllegalArgumentException("金額を指定してください。");
                    long value = Long.parseLong(args[3]);
                    if (value <= 0) throw new IllegalArgumentException("金額は正の整数で指定してください。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "banknote", notes.create(value));
                }
                case "spawn_egg" -> {
                    if (args.length < 4) throw new IllegalArgumentException("NPC ID を指定してください。");
                    if (args.length > 4) throw new IllegalArgumentException("引数が多すぎます: spawn_egg は NPC ID までです。");
                    int npcId = Integer.parseInt(args[3]);
                    if (npcId <= 0) throw new IllegalArgumentException("NPC ID は正の整数で指定してください。");
                    deliver(sender, PlayerTargets.online(sender, args[1]), "spawn_egg",
                            NpcSpawnEggListener.egg(npcId));
                }
                default -> give.onCommand(sender, command, label, Arrays.copyOfRange(args, 1, args.length));
            }
        } catch (NumberFormatException e) {
            sender.sendMessage(GameError.format("数値を指定してください。"));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(e.getMessage() == null
                    ? GameError.usage("/kitem give <プレイヤー> <識別子> [値] [データ...]") : GameError.format(e.getMessage()));
        }
        return true;
    }

    private static void deliver(CommandSender sender, Player target, String kind, ItemStack item) {
        var leftover = target.getInventory().addItem(item);
        if (leftover.isEmpty()) {
            var meta = item.getItemMeta();
            String name = meta != null && meta.displayName() instanceof net.kyori.adventure.text.TextComponent text
                    ? text.content() : kind;
            sender.sendMessage("§a" + target.getName() + " に " + name + " を渡しました。");
        } else {
            sender.sendMessage(GameError.format("インベントリが満杯のため渡せませんでした: " + target.getName()));
        }
    }
}
