package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.infrastructure.country.CountryManagementItem;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import org.bukkit.entity.Player;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;

/** Operator management of countries and their kings. Player invitation UIs are out of the first release. */
public final class CountryAdminCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.country.admin";

    private final CountryRepository countries;
    private final CountryService service;
    private final CountryUpdateCommand update;

    public CountryAdminCommand(CountryRepository countries, CountryService service, CountryUpdateCommand update) {
        this.countries = countries;
        this.service = service;
        this.update = update;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        try {
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(List.of("create", "rename", "delete", "king", "item", "manage", "import", "export"), args[0]);
                case 2 -> args[0].equals("king")
                        ? CommandCompletions.filter(List.of("add", "remove"), args[1])
                        : args[0].equals("item") ? CommandCompletions.onlinePlayers(args[1])
                        : (args[0].equals("rename") || args[0].equals("delete")) ? countryIds(args[1]) : List.of();
                case 3 -> args[0].equals("king") ? countryIds(args[2]) : List.of();
                case 4 -> args[0].equals("king") ? CommandCompletions.onlinePlayers(args[3]) : List.of();
                default -> List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> countryIds(String prefix) throws SQLException {
        var ids = new ArrayList<String>();
        for (var country : countries.all()) ids.add(String.valueOf(country.id()));
        return CommandCompletions.filter(ids, prefix);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            if (args.length == 0) throw new IllegalArgumentException();
            String action = args[0].toLowerCase(Locale.ROOT);
            switch (action) {
                case "create" -> {
                    if (args.length != 3) throw new IllegalArgumentException();
                    countries.save(new Country(Integer.parseInt(args[1]), args[2], List.of()));
                }
                case "rename" -> {
                    if (args.length != 3) throw new IllegalArgumentException();
                    int id = Integer.parseInt(args[1]);
                    var country = existing(id);
                    countries.save(new Country(id, args[2], country.kings()));
                }
                case "king" -> {
                    if (args.length != 4) throw new IllegalArgumentException();
                    int id = Integer.parseInt(args[2]);
                    var country = existing(id);
                    var kings = new ArrayList<>(country.kings());
                    UUID king = PlayerTargets.uuid(sender, args[3]);
                    if (args[1].equals("add")) {
                        if (kings.contains(king)) throw new IllegalArgumentException("既に国王です: " + king);
                        kings.add(king);
                    } else if (args[1].equals("remove")) {
                        if (!kings.remove(king)) throw new IllegalArgumentException("国王ではありません: " + king);
                    } else {
                        throw new IllegalArgumentException();
                    }
                    countries.save(new Country(id, country.name(), kings));
                }
                case "delete" -> {
                    if (args.length != 2) throw new IllegalArgumentException();
                    service.delete(Integer.parseInt(args[1]));
                    sender.sendMessage("§a国を削除しました。");
                    return true;
                }
                case "item" -> {
                    if (args.length > 2) throw new IllegalArgumentException();
                    Player target;
                    if (args.length == 2) {
                        target = PlayerTargets.online(sender, args[1]);
                    } else if (sender instanceof Player player) {
                        target = player;
                    } else {
                        throw new IllegalArgumentException("プレイヤーを指定してください。");
                    }
                    var leftover = target.getInventory().addItem(CountryManagementItem.create());
                    if (leftover.isEmpty()) {
                        sender.sendMessage("§a国管理の帳簿を渡しました: " + target.getName());
                    } else {
                        sender.sendMessage("§cインベントリが満杯のため渡せませんでした: " + target.getName());
                    }
                    return true;
                }
                case "manage" -> {
                    if (args.length != 1) throw new IllegalArgumentException();
                    if (!(sender instanceof Player player)) throw new IllegalArgumentException("プレイヤーのみ実行できます。");
                    player.performCommand(CountryManagementListener.KING_COMMAND);
                    return true;
                }
                case "import", "export" -> {
                    if (args.length != 1) throw new IllegalArgumentException();
                    update.run(sender, action);
                    return true;
                }
                default -> throw new IllegalArgumentException();
            }
            sender.sendMessage("§a国を更新しました。");
        } catch (NumberFormatException e) {
            sender.sendMessage("§cID は整数で指定してください。");
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /kcountry <create|rename|delete> <ID> [名前] | /kcountry king <add|remove> <ID> <プレイヤー> | /kcountry item [プレイヤー] | /kcountry manage | /kcountry import|export"
                    : e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage("§c国の保存に失敗しました。");
        }
        return true;
    }

    private Country existing(int id) throws SQLException {
        return countries.find(id).orElseThrow(() -> new IllegalArgumentException("存在しない国 ID です: " + id));
    }
}
