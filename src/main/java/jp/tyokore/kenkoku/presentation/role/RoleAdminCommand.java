package jp.tyokore.kenkoku.presentation.role;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import jp.tyokore.kenkoku.presentation.command.CommandList;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

/** Operator management of player roles: /krole list [country]|assign|remove|reload. */
public final class RoleAdminCommand implements CommandExecutor, TabCompleter {
    public static final String PERMISSION = "kenkoku.role.admin";
    private static final List<String> SUBCOMMANDS = List.of("list", "assign", "remove", "reload");
    private static final String USAGE =
            "/krole list [国名] [--page 番号] | /krole assign <プレイヤー> <役職> | /krole remove <プレイヤー> <役職> | /krole reload";

    private final RoleService service;
    private final RolePermissionApplier applier;
    private final Supplier<Collection<Player>> onlinePlayers;
    private final Supplier<Boolean> reload;
    private final NationalityRepository nationalities;
    private final CountryRepository countries;

    public RoleAdminCommand(RoleService service, RolePermissionApplier applier,
                             Supplier<Collection<Player>> onlinePlayers, Supplier<Boolean> reload,
                             NationalityRepository nationalities, CountryRepository countries) {
        this.service = java.util.Objects.requireNonNull(service);
        this.applier = java.util.Objects.requireNonNull(applier);
        this.onlinePlayers = java.util.Objects.requireNonNull(onlinePlayers);
        this.reload = java.util.Objects.requireNonNull(reload);
        this.nationalities = java.util.Objects.requireNonNull(nationalities);
        this.countries = java.util.Objects.requireNonNull(countries);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) return List.of();
        try {
            if (args.length > 1 && args[0].equals("list")) {
                var names = countryNames();
                var result = new ArrayList<>(CommandCompletions.words(names, args, 1));
                if (args.length == 2 || names.contains(String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length - 1))))
                    result.addAll(CommandCompletions.filter(List.of("--page"), args[args.length - 1]));
                return result;
            }
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(SUBCOMMANDS, args[0]);
                case 2 -> switch (args[0]) {
                    case "assign", "remove" -> CommandCompletions.players(CommandCompletions.visibleNames(sender, onlinePlayers.get()), args[1]);
                    default -> List.of();
                };
                case 3 -> (args[0].equals("assign") || args[0].equals("remove"))
                        ? CommandCompletions.filter(roleIds(), args[2]) : List.of();
                default -> List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> roleIds() {
        // definitions() is already sorted (TreeMap in RoleService).
        return new ArrayList<>(service.definitions().keySet());
    }

    private List<String> countryNames() throws SQLException {
        var names = new LinkedHashSet<String>();
        for (var country : countries.activeNames()) names.add(country.name());
        return new ArrayList<>(names);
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
                    boolean paged = args.length >= 3 && args[args.length - 2].equals("--page");
                    int end = paged ? args.length - 2 : args.length;
                    list(sender, end == 1 ? null : String.join(" ", java.util.Arrays.copyOfRange(args, 1, end)),
                            paged ? args[end + 1] : "1");
                }
                case "assign", "remove" -> {
                    if (args.length != 3) throw new IllegalArgumentException();
                    if (!jp.tyokore.kenkoku.domain.role.RoleDefinition.ID_PATTERN.matcher(args[2]).matches()) {
                        throw new IllegalArgumentException("役職IDは半角英小文字・数字・ハイフン・下線で1〜255文字にしてください。");
                    }
                    var targetId = PlayerTargets.uuid(sender, args[1]);
                    if (args[0].equals("assign")) service.assign(targetId, args[2]);
                    else service.remove(targetId, args[2]);
                    var target = Bukkit.getPlayer(targetId);
                    if (target != null && !applier.apply(target)) {
                        sender.sendMessage(GameError.format("権限の反映に失敗しました。"));
                    } else {
                        String name = service.find(args[2]).map(role -> role.name()).orElse(args[2]);
                        sender.sendMessage("§a" + name + " を " + PlayerTargets.displayName(targetId) + " に"
                                + (args[0].equals("assign") ? "付与" : "解除") + "しました。");
                    }
                }
                case "reload" -> {
                    if (args.length != 1) throw new IllegalArgumentException();
                    if (Boolean.TRUE.equals(reload.get())) {
                        sender.sendMessage("§a役職定義を再読込しました。");
                    } else {
                        sender.sendMessage(GameError.format("役職定義の再読込に失敗しました。旧定義を維持しています。"));
                    }
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage(e.getMessage() == null
                    ? GameError.usage(USAGE) : GameError.format(e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage(GameError.format("役職の保存に失敗しました。"));
        }
        return true;
    }

    /**
     * All stored assignments (offline holders included), optionally limited to one country name.
     * Roles that no longer have a definition are still listed, marked as undefined.
     */
    private void list(CommandSender sender, String countryFilter, String page) {
        var definitions = service.definitions();
        var holdersByRole = new LinkedHashMap<String, List<String>>();
        for (String roleId : definitions.keySet()) holdersByRole.put(roleId, new ArrayList<>());
        boolean hasAssignments = false;
        try {
            var countryNames = new HashMap<Integer, String>();
            for (var country : countries.activeNames()) countryNames.put(country.id(), country.name());
            if (countryFilter != null && !countryNames.containsValue(countryFilter)) {
                sender.sendMessage(GameError.format("存在しない国名です: " + countryFilter));
                return;
            }
            var names = new HashMap<UUID, String>();
            var countryIds = nationalities.memberships();
            for (var assignment : service.allAssignments()) {
                hasAssignments = true;
                var countryId = countryIds.get(assignment.player());
                String countryName = countryId == null ? null : countryNames.get(countryId);
                if (countryFilter != null && !countryFilter.equals(countryName)) continue;
                String nationality = countryId == null ? "無所属"
                        : countryName != null ? countryName : "国名不明";
                holdersByRole.computeIfAbsent(assignment.roleId(), key -> new ArrayList<>())
                        .add(playerName(assignment.player(), names) + " (" + nationality + ")");
            }
        } catch (SQLException e) {
            sender.sendMessage(GameError.format("役職の読込に失敗しました。"));
            return;
        }
        var rows = new ArrayList<String>();
        for (String id : new java.util.TreeSet<>(holdersByRole.keySet())) {
            var holders = holdersByRole.get(id);
            holders.sort(String::compareTo);
            String name = definitions.containsKey(id) ? definitions.get(id).name() : id + " (定義なし)";
            if (holders.isEmpty()) rows.add(name + " なし");
            for (String holder : holders) rows.add(name + " " + holder);
        }
        if (rows.size() > 10 || !page.equals("1")) {
            CommandList.page(sender, "役職一覧", rows, page,
                    "/krole list" + (countryFilter == null ? "" : " " + countryFilter) + " --page");
            return;
        }
        sender.sendMessage("§a=== 役職一覧 ===");
        if (definitions.isEmpty() && !hasAssignments) {
            sender.sendMessage("§7- §e登録されていません");
            return;
        }
        for (var definition : definitions.values()) {
            var holders = holdersByRole.get(definition.id());
            CommandList.section(sender, definition.name(), holders);
        }
        var undefinedIds = new java.util.TreeSet<>(holdersByRole.keySet());
        undefinedIds.removeAll(definitions.keySet());
        for (String roleId : undefinedIds) {
            CommandList.section(sender, roleId + " (定義なし)", holdersByRole.get(roleId));
        }
    }

    /** Resolves each UUID at most once per command run; offline names come from the server profile. */
    private static String playerName(UUID id, Map<UUID, String> cache) {
        return cache.computeIfAbsent(id, PlayerTargets::displayName);
    }
}
