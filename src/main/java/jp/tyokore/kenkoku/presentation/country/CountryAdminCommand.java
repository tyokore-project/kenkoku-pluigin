package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.CountryManagementItem;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import jp.tyokore.kenkoku.presentation.role.RolePermissionApplier;

/** Operator management of countries and their kings. Player invitation UIs are out of the first release. */
public final class CountryAdminCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.country.admin";
    /** Role assigned to a player when they are made king. */
    public static final String KING_ROLE = "king";

    private final CountryRepository countries;
    private final CountryService service;
    private final CountryUpdateCommand update;
    private final NationalityRepository nationalities;
    private final RoleService roles;
    private final RolePermissionApplier applier;

    public CountryAdminCommand(CountryRepository countries, CountryService service, CountryUpdateCommand update,
                               NationalityRepository nationalities, RoleService roles,
                               RolePermissionApplier applier) {
        this.countries = countries;
        this.service = service;
        this.update = update;
        this.nationalities = nationalities;
        this.roles = roles;
        this.applier = applier;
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
                case 3 -> args[0].equals("king") ? countryNames(args[2]) : List.of();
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

    private List<String> countryNames(String prefix) throws SQLException {
        var names = new ArrayList<String>();
        for (var country : countries.all()) names.add(country.name());
        return CommandCompletions.filter(names, prefix);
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
                    var country = existing(args[2]);
                    var kings = new ArrayList<>(country.kings());
                    UUID king = PlayerTargets.uuid(sender, args[3]);
                    if (args[1].equals("add")) {
                        if (kings.contains(king)) throw new IllegalArgumentException("既に国王です: " + king);
                        boolean join = canJoin(country.id(), king);
                        kings.add(king);
                        countries.save(new Country(country.id(), country.name(), kings));
                        if (join) nationalities.assign(king, country.id());
                        assignKingRole(sender, king);
                    } else if (args[1].equals("remove")) {
                        if (!kings.remove(king)) throw new IllegalArgumentException("国王ではありません: " + king);
                        countries.save(new Country(country.id(), country.name(), kings));
                    } else {
                        throw new IllegalArgumentException();
                    }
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
                    ? "使い方: /kcountry <create|rename|delete> <ID> [名前] | /kcountry king <add|remove> <国名> <プレイヤー> | /kcountry item [プレイヤー] | /kcountry manage | /kcountry import|export"
                    : e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage("§c国の保存に失敗しました。");
        }
        return true;
    }

    /**
     * True when the player has no country yet, false when already a member of
     * this one. A player in another country is rejected so they are never
     * moved silently.
     */
    private boolean canJoin(int countryId, UUID player) throws SQLException {
        var current = nationalities.countryOf(player);
        if (current.isEmpty()) return true;
        if (current.getAsInt() == countryId) return false;
        String name = countries.find(current.getAsInt()).map(Country::name)
                .orElse("国#" + current.getAsInt());
        throw new IllegalArgumentException("既に別の国に所属しています（" + name + "）。先に所属を解除してください。");
    }

    /** Assigns the king role and reapplies permissions for an online king; a missing definition only warns. */
    private void assignKingRole(CommandSender sender, UUID king) throws SQLException {
        if (roles.find(KING_ROLE).isEmpty()) {
            sender.sendMessage("§e役職 " + KING_ROLE + " の定義が無いため、国王ロールは付与していません。");
            return;
        }
        roles.assign(king, KING_ROLE);
        var online = Bukkit.getPlayer(king);
        if (online != null && !applier.apply(online)) {
            sender.sendMessage("§c国王ロールの権限反映に失敗しました。");
        }
    }

    private Country existing(int id) throws SQLException {
        return countries.find(id).orElseThrow(() -> new IllegalArgumentException("存在しない国 ID です: " + id));
    }

    private Country existing(String name) throws SQLException {
        for (var country : countries.all()) {
            if (country.name().equalsIgnoreCase(name)) return country;
        }
        throw new IllegalArgumentException("存在しない国名です: " + name);
    }
}
