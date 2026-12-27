package jp.tyokore.kenkoku.presentation.organization;

import java.sql.SQLException;
import java.util.Arrays;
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
            sender.sendMessage("§cプレイヤー専用です。");
            return true;
        }
        UUID actor = player.getUniqueId();
        try {
            if (args.length == 0 || !ACTIONS.contains(args[0])) return false;
            switch (args[0]) {
                case "caste" -> { return caste(player, args); }
                case "create" -> {
                    if (args.length < 2) return false;
                    String name = String.join(" ", Arrays.copyOfRange(args, 1, args.length)).strip();
                    player.sendMessage("§a独立組織を作成しました。ID " + organizations.create(actor, name));
                }
                case "list" -> {
                    if (args.length != 1) return false;
                    var memberships = organizations.memberships(actor);
                    if (memberships.isEmpty()) player.sendMessage("所属する独立組織はありません。");
                    for (var entry : memberships) {
                        player.sendMessage((entry.host() ? "【ホスト】" : "【メンバー】") + entry.name() + " ID " + entry.id());
                    }
                }
                default -> {
                    if (args.length < 2) return false;
                    UUID id;
                    try {
                        id = UUID.fromString(args[1]);
                    } catch (IllegalArgumentException e) {
                        throw new IllegalArgumentException("組織IDは /korg list で確認してください。");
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
            player.sendMessage("§c" + e.getMessage());
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Organization operation failed", e);
            player.sendMessage("§c処理結果を確認できません。所属を確認してください。");
        }
        return true;
    }

    private static UUID memberTarget(Player player, String value) {
        if (value.length() != 36 || value.startsWith("@")) return PlayerTargets.onlineUuid(player, value);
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
                    if (args.length != 3) return false;
                    var entries = castes.list(id, actor);
                    if (entries.isEmpty()) player.sendMessage("カーストは未定義です。");
                    for (var entry : entries) player.sendMessage(entry.level() + " " + entry.name());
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
            confirmations.put(actor, new Confirmation(id, now));
            player.sendMessage("§e「" + name + "」を解散します。30秒以内に再確認してください。 /korg disband " + id + " confirm");
        } else if (args.length == 3 && args[2].equals("confirm")) {
            if (pending == null || !pending.id().equals(id)) {
                throw new IllegalArgumentException("先に /korg disband <組織ID> で解散を確認してください。");
            }
            player.sendMessage("§a「" + organizations.disband(id, actor, true) + "」を解散しました。");
        } else return false;
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || args.length == 0) return List.of();
        if (args.length == 1) return CommandCompletions.filter(ACTIONS, args[0]);
        if (args[0].equals("caste")) {
            if (args.length == 3) return CommandCompletions.filter(CASTE_ACTIONS, args[2]);
            if (args.length == 4 && List.of("show", "set", "clear").contains(args[2])) {
                return CommandCompletions.onlinePlayers(sender, args[3]);
            }
        }
        boolean leave = args[0].equals("leave");
        if (!ACTIONS.contains(args[0]) || args[0].equals("list") || args[0].equals("create")) return List.of();
        if (args.length == 3 && List.of("add", "remove", "promote").contains(args[0])) return CommandCompletions.onlinePlayers(sender, args[2]);
        if (args.length != 2) return List.of();
        try {
            if (args[0].equals("caste")) return CommandCompletions.filter(castes.scopes(player.getUniqueId()), args[1]);
            return CommandCompletions.filter(organizations.memberships(player.getUniqueId()).stream()
                    .filter(entry -> leave || entry.host()).map(entry -> entry.id().toString()).toList(), args[1]);
        } catch (SQLException e) {
            logger.log(Level.WARNING, "Cannot list organizations", e);
            return List.of();
        }
    }
}
