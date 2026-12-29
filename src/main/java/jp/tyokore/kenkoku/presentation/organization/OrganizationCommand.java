package jp.tyokore.kenkoku.presentation.organization;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.Arrays;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository.Target;
import jp.tyokore.kenkoku.presentation.command.CommandList;
import jp.tyokore.kenkoku.presentation.command.ScopeNames;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Change;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public final class OrganizationCommand implements TabExecutor {
    private record Confirmation(UUID id, long started) {}
    private final HashMap<UUID, Confirmation> confirmations = new HashMap<>();
    private final OrganizationRepository organizations;
    private final CasteRepository castes;
    private final Logger logger;

    public OrganizationCommand(OrganizationRepository organizations, CasteRepository castes, Logger logger) {
        this.organizations = organizations;
        this.logger = logger;
        this.castes = castes;
    }

    private static final List<String> ACTIONS = List.of("create", "list", "add", "remove", "promote", "leave", "resign", "disband", "caste");
    private static final List<String> CASTE_ACTIONS = List.of("list", "show", "define", "set", "clear");

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(GameError.format("ゲーム内で実行してください。"));
            return true;
        }
        UUID actor = player.getUniqueId();
        try {
            if (args.length == 0 || !ACTIONS.contains(args[0])) return false;
            switch (args[0]) {
                case "caste" -> {
                    if (args.length < 3) return false;
                    return caste(player, normalize(actor, args));
                }
                case "create" -> {
                    if (args.length < 2) return false;
                    String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).strip();
                    organizations.create(actor, name);
                    player.sendMessage("§a独立組織「" + name + "」を作成しました。");
                }
                case "list" -> {
                    if (args.length > 2) return false;
                    var rows = targets(actor, false).stream().map(t -> t.name()
                            + (t.manager() ? " 【ホスト】" : " 【メンバー】")).toList();
                    CommandList.page(player, "所属する独立組織", rows, args.length == 2 ? args[1] : "1", "/korg list");
                }
                default -> {
                    if (args.length < 2) return false;
                    args = normalize(actor, args);
                    UUID id;
                    try {
                        id = UUID.fromString(args[1]);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("組織名は /korg list で確認してください。");
                    }
                    if (args[0].equals("disband")) return disband(player, id, args);
                    Change change = Change.valueOf(args[0].toUpperCase(Locale.ROOT));
                    boolean self = change == Change.LEAVE || change == Change.RESIGN;
                    if (args.length != (self ? 2 : 3)) return false;
                    UUID target = switch (change) {
                        case LEAVE, RESIGN -> actor;
                        case ADD, PROMOTE -> PlayerTargets.onlineUuid(player, args[2]);
                        case REMOVE -> memberTarget(player, args[2]);
                    };
                    organizations.change(id, actor, change, target);
                    player.sendMessage("§a独立組織の所属を更新しました。");
                }
            }
        } catch (IllegalArgumentException e) {
            player.sendMessage(GameError.format(e.getMessage()));
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Organization operation failed", e);
            player.sendMessage(GameError.format("処理結果を確認できません。所属を確認してください。"));
        }
        return true;
    }

    private static UUID memberTarget(Player player, String value) {
        if (value.length() != 36 || value.startsWith("@")) return PlayerTargets.uuid(player, value);
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("対象者はオンライン名またはUUIDで指定してください。");
        }
    }

    private boolean caste(Player player, String[] args) throws SQLException {
        if (args.length < 3) return false;
        UUID actor = player.getUniqueId();
        String id = args[1];
        try {
            switch (args[2]) {
                case "list" -> {
                    if (args.length > 4) return false;
                    var rows = castes.list(id, actor).stream().map(c -> c.name() + " （段階 " + c.level() + "）").toList();
                    CommandList.page(player, "カースト", rows, args.length == 4 ? args[3] : "1", "/korg caste <対象名> list");
                }
                case "define" -> {
                    if (args.length < 5) return false;
                    String name = String.join(" ", Arrays.copyOfRange(args, 4, args.length)).strip();
                    castes.define(id, actor, new CasteRepository.Caste(Integer.parseInt(args[3]), name));
                    player.sendMessage("§aカーストの定義を保存しました。");
                }
                case "show", "set", "clear" -> {
                    boolean show = args[2].equals("show");
                    boolean set = args[2].equals("set");
                    if (args.length != (set ? 5 : 4) && !(show && args.length == 3)) return false;
                    UUID target = args.length == 3 ? actor : memberTarget(player, args[3]);
                    if (show) {
                        var entry = castes.show(id, actor, target);
                        player.sendMessage("カースト " + entry.map(c -> c.level() + " " + c.name()).orElse("未割り当て"));
                    } else {
                        castes.assign(id, actor, target, set ? Integer.valueOf(args[4]) : null);
                        player.sendMessage("§aカーストの割り当てを更新しました。");
                    }
                }
                default -> { return false; }
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("段階は整数で指定してください。");
        }
        return true;
    }

    private boolean disband(Player player, UUID id, String[] args) throws SQLException {
        UUID actor = player.getUniqueId();
        long now = System.nanoTime();
        confirmations.values().removeIf(entry -> now - entry.started() >= 30_000_000_000L);
        Confirmation pending = confirmations.remove(actor);
        if (args.length == 2) {
            String name = organizations.disband(id, actor, false);
            String label = targets(actor, false).stream().filter(t -> t.id().equals(id.toString()))
                    .map(Target::name).findFirst().orElse(name);
            confirmations.put(actor, new Confirmation(id, now));
            player.sendMessage("§e「" + name + "」を解散します。30秒以内に再確認してください。 /korg disband " + label + " confirm");
        } else if (args.length == 3 && args[2].equals("confirm")) {
            if (pending == null || !pending.id().equals(id)) {
                throw new IllegalArgumentException("先に /korg disband <組織名> で解散を確認してください。");
            }
            player.sendMessage("§a「" + organizations.disband(id, actor, true) + "」を解散しました。");
        } else return false;
        return true;
    }

    private List<Target> targets(UUID actor, boolean caste) throws SQLException {
        return ScopeNames.labels(caste ? castes.targets(actor) : organizations.memberships(actor).stream()
                .map(m -> new Target(m.id().toString(), m.name(), m.host())).toList());
    }

    private String[] normalize(UUID actor, String[] args) throws SQLException {
        boolean caste = args[0].equals("caste");
        if (ScopeNames.legacy(args[1]) && (caste || args[1].length() == 36)) return args;
        var visible = targets(actor, caste);
        int end = args.length;
        if (caste) {
            int matched = -1;
            for (int i = 2; i < args.length; i++) {
                if (!CASTE_ACTIONS.contains(args[i])) continue;
                String name = ScopeNames.join(args, 1, i);
                if (visible.stream().noneMatch(t -> t.name().equalsIgnoreCase(name))) continue;
                if (matched != -1) throw new IllegalArgumentException("対象名を一意に特定できません。");
                matched = i;
            }
            if (matched == -1) throw new IllegalArgumentException("対象名とカースト操作を確認してください。");
            end = matched;
        } else if (List.of("add", "remove", "promote").contains(args[0])
                || (args[0].equals("disband") && args.length > 2 && args[end - 1].equals("confirm"))) {
            end--;
        }
        var target = ScopeNames.resolve(visible, ScopeNames.join(args, 1, end));
        var result = new String[args.length - end + 2];
        result[0] = args[0];
        result[1] = target.id();
        System.arraycopy(args, end, result, 2, args.length - end);
        return result;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || args.length == 0) return List.of();
        if (args.length == 1) return CommandCompletions.filter(ACTIONS, args[0]);
        String action = args[0];
        if (!ACTIONS.contains(action) || action.equals("create") || action.equals("list")) return List.of();
        UUID actor = player.getUniqueId();
        boolean caste = action.equals("caste");
        String prefix = args[args.length - 1];
        try {
            var scopes = targets(actor, caste).stream().filter(t -> caste || action.equals("leave") || t.manager()).toList();
            var options = new java.util.LinkedHashSet<>(ScopeNames.complete(scopes, args, 1));
            for (var scope : scopes) {
                int end = scope.id().equals(args[1]) ? 2 : 1 + scope.name().split(" ", -1).length;
                if (end >= args.length) continue;
                String input = ScopeNames.join(args, 1, end);
                if (!scope.id().equals(input) && !scope.name().equalsIgnoreCase(input)) continue;
                int offset = args.length - end;
                if (caste && offset == 1) {
                    options.addAll(CommandCompletions.filter(scope.manager() ? CASTE_ACTIONS : List.of("list", "show"), prefix));
                } else if (action.equals("disband") && offset == 1) {
                    var pending = confirmations.get(actor);
                    if (pending != null && pending.id().toString().equals(scope.id())
                            && System.nanoTime() - pending.started() < 30_000_000_000L)
                        options.addAll(CommandCompletions.filter(List.of("confirm"), prefix));
                } else if (caste && scope.manager() && offset == 3 && args[end].equals("set")) {
                    options.addAll(CommandCompletions.filter(castes.list(scope.id(), actor).stream()
                            .map(c -> Integer.toString(c.level())).toList(), prefix));
                } else if ((!caste && offset == 1 && List.of("add", "remove", "promote").contains(action))
                        || (caste && offset == 2 && (args[end].equals("show")
                            || scope.manager() && List.of("set", "clear").contains(args[end])))) {
                    var members = castes.roster(scope.id(), actor);
                    var candidates = org.bukkit.Bukkit.getOnlinePlayers().stream().filter(p -> {
                        Boolean host = members.get(p.getUniqueId());
                        return action.equals("add") ? host == null : host != null && (caste || !host);
                    }).toList();
                    options.addAll(CommandCompletions.filter(CommandCompletions.visibleNames(sender, candidates), prefix));
                }
            }
            return List.copyOf(options);
        } catch (SQLException | IllegalArgumentException e) {
            logger.log(Level.WARNING, "Cannot list organizations", e);
            return List.of();
        }
    }
}
