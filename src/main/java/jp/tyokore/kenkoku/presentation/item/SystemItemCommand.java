package jp.tyokore.kenkoku.presentation.item;

import java.util.List;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnEggListener;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Gives the items the plugin itself needs: wallet, banknote and NPC spawn egg. */
public final class SystemItemCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.item.admin";

    private final BanknoteFactory notes;

    public SystemItemCommand(BanknoteFactory notes) {
        this.notes = notes;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        return switch (args.length) {
            case 1 -> CommandCompletions.filter(List.of("wallet", "banknote", "spawn_egg"), args[0]);
            case 2 -> args[0].equals("wallet") ? CommandCompletions.onlinePlayers(args[1]) : List.of();
            case 3 -> args[0].equals("wallet") ? List.of() : CommandCompletions.onlinePlayers(args[2]);
            default -> List.of();
        };
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            if (args.length == 0) throw new IllegalArgumentException();
            String kind = args[0];
            Player target;
            ItemStack item;
            switch (kind) {
                case "wallet" -> {
                    if (args.length > 2) throw new IllegalArgumentException();
                    target = target(sender, args, 1);
                    item = WalletFactory.create();
                }
                case "banknote" -> {
                    if (args.length < 2 || args.length > 3) throw new IllegalArgumentException();
                    long value = Long.parseLong(args[1]);
                    if (value <= 0) throw new IllegalArgumentException("金額は正の整数で指定してください。");
                    target = target(sender, args, 2);
                    item = notes.create(value);
                }
                case "spawn_egg" -> {
                    if (args.length < 2 || args.length > 3) throw new IllegalArgumentException();
                    int npcId = Integer.parseInt(args[1]);
                    target = target(sender, args, 2);
                    item = NpcSpawnEggListener.egg(npcId);
                }
                default -> throw new IllegalArgumentException();
            }
            var leftover = target.getInventory().addItem(item);
            if (leftover.isEmpty()) {
                sender.sendMessage("§a" + target.getName() + " に " + kind + " を渡しました。");
            } else {
                sender.sendMessage("§cインベントリが満杯のため渡せませんでした: " + target.getName());
            }
        } catch (NumberFormatException e) {
            sender.sendMessage("§c数値を指定してください。");
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /ksystemitem <wallet|banknote|spawn_egg> [値] [プレイヤー]" : e.getMessage()));
        }
        return true;
    }

    private static Player target(CommandSender sender, String[] args, int index) {
        if (args.length > index) return PlayerTargets.online(sender, args[index]);
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("プレイヤーを指定してください。");
    }
}
