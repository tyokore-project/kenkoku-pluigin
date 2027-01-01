package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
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
    private final RoleService roles;
    private final RolePermissionApplier applier;

    private final java.util.function.Consumer<Player> manage;

    public CountryAdminCommand(CountryRepository countries, CountryService service, CountryUpdateCommand update,
                               RoleService roles, RolePermissionApplier applier, java.util.function.Consumer<Player> manage) {
        this.manage = manage;
        this.countries = countries;
        this.service = service;
        this.update = update;
        this.roles = roles;
        this.applier = applier;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION) || args.length == 0) return List.of();
        try {
            if (args.length >= 3 && args[0].equals("king")) {
                if (!List.of("add", "remove").contains(args[1])) return List.of();
                var names = labels(countries);
                var options = new java.util.ArrayList<>(CommandCompletions.words(names, args, 2));
                if (args.length > 3 && names.contains(String.join(" ", Arrays.copyOfRange(args, 2, args.length - 1))))
                    options.addAll(CommandCompletions.onlinePlayers(sender, args[args.length - 1]));
                return options;
            }
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(List.of("create", "rename", "delete", "king", "manage", "import", "export"), args[0]);
                case 2 -> args[0].equals("king")
                        ? CommandCompletions.filter(List.of("add", "remove"), args[1])
                        : (args[0].equals("rename") || args[0].equals("delete")) ? countryNames(args, 1) : List.of();
                default -> (args[0].equals("rename") || args[0].equals("delete")) ? countryNames(args, 1) : List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    /** Completes the remainder of the last argument, so names with spaces can be completed word by word. */
    private List<String> countryNames(String[] args, int start) throws SQLException {
        var names = labels(countries);
        if (args[0].equals("rename")) {
            names = names.stream().map(n -> n.contains(" -- ") || n.endsWith(" --") || n.startsWith("-- ")
                    || n.equals("--") || n.startsWith("「") ? "「" + n + "」" : n).toList();
        }
        return CommandCompletions.words(names, args, start);
    }

    static List<String> labels(CountryRepository countries) throws SQLException {
        return countries.activeNames().stream().map(CountryRepository.CountryName::name)
                .map(name -> numericId(name) != null || name.startsWith("国:") ? "国:" + name : name).toList();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length == 0) throw new IllegalArgumentException();
            String action = args[0].toLowerCase(Locale.ROOT);
            switch (action) {
                case "create" -> {
                    if (args.length < 3) throw new IllegalArgumentException();
                    String created = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                    int id = Integer.parseInt(args[1]);
                    if (id < 1) throw new IllegalArgumentException("国IDは1以上の整数で指定してください。");
                    countries.create(id, created);
                    sender.sendMessage("§a国「" + created + "」を作成しました。");
                    return true;
                }
                case "rename" -> {
                    rename(sender, args);
                    return true;
                }
                case "king" -> {
                    if (args.length < 4) throw new IllegalArgumentException();
                    var country = country(String.join(" ", Arrays.copyOfRange(args, 2, args.length - 1)));
                    UUID king = PlayerTargets.uuid(sender, args[args.length - 1]);
                    if (args[1].equals("add")) {
                        boolean defined = roles.find(KING_ROLE).isPresent();
                        countries.addKing(country.id(), king, defined);
                        if (!defined) {
                            sender.sendMessage("§e役職 king の定義が無いため、国王ロールは付与していません。");
                        } else {
                            refreshPermissions(sender, king, false);
                        }
                    } else if (args[1].equals("remove")) {
                        countries.removeKing(country.id(), king);
                        refreshPermissions(sender, king, true);
                    } else {
                        throw new IllegalArgumentException();
                    }
                    sender.sendMessage("§a国「" + country.name() + "」の国王 " + PlayerTargets.displayName(king) + " を更新しました。");
                    return true;
                }
                case "delete" -> {
                    if (args.length < 2) throw new IllegalArgumentException();
                    var country = country(String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                    service.delete(country.id());
                    sender.sendMessage("§a国「" + country.name() + "」を削除しました。");
                    return true;
                }
                case "manage" -> {
                    if (args.length != 1) throw new IllegalArgumentException();
                    if (!(sender instanceof Player player)) throw new IllegalArgumentException("プレイヤーのみ実行できます。");
                    manage.accept(player);
                    return true;
                }
                case "import", "export" -> {
                    if (action.equals("import") && args.length == 2 && args[1].matches("[0-9]+")) {
                        update.page(sender, args[1]);
                        return true;
                    }
                    if (args.length != 1) throw new IllegalArgumentException();
                    update.run(sender, action);
                    return true;
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (NumberFormatException e) {
            sender.sendMessage(GameError.format("ID は整数で指定してください。"));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(e.getMessage() == null
                    ? GameError.usage("/kcountry create <ID> <名前> | /kcountry rename <国名> <新しい国名> | /kcountry delete <国名> | /kcountry king <add|remove> <国名> <プレイヤー> | /kcountry manage | /kcountry import [ページ]|export") : GameError.format(e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage(GameError.format("国の保存に失敗しました。"));
        }
        return true;
    }

    private void refreshPermissions(CommandSender sender, UUID king, boolean removing) {
        var online = Bukkit.getPlayer(king);
        if (online != null && !applier.apply(online)) {
            if (removing) {
                applier.detach(online);
                sender.sendMessage(GameError.format(PlayerTargets.displayName(king)
                        + " の権限を再取得できなかったため、役職権限を一時解除しました。再参加してください。"));
            } else {
                sender.sendMessage(GameError.format(PlayerTargets.displayName(king) + " の国王ロールの権限反映に失敗しました。"));
            }
        }
    }

    private void rename(CommandSender sender, String[] args) throws SQLException {
        if (args.length < 3) throw new IllegalArgumentException();
        int boundary = 1;
        if (args[1].startsWith("「")) {
            while (boundary < args.length && !args[boundary].endsWith("」")) boundary++;
            if (boundary == args.length) throw new IllegalArgumentException();
            boundary++;
        }
        int separator = -1;
        for (int i = boundary; i < args.length; i++) {
            if (args[i].equals("--")) { separator = i; break; }
        }
        if (separator >= 0) {
            String input = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            if (countries.activeNames().stream().anyMatch(c -> (" " + c.name() + " ").contains(" -- ")
                    && (input + " ").regionMatches(true, 0, c.name() + " ", 0, c.name().length() + 1))) {
                throw new IllegalArgumentException("区切りと国名が重複しています。補完から選び直してください。");
            }
        }
        int end = separator == -1 ? args.length - 1 : separator;
        if (end <= 1 || separator == args.length - 1) throw new IllegalArgumentException();
        String old = String.join(" ", Arrays.copyOfRange(args, 1, end));
        if (boundary > 1) {
            if (boundary != end) throw new IllegalArgumentException();
            old = old.substring(1, old.length() - 1);
        }
        var target = country(old);
        Country current = existing(target.id());
        String newName = String.join(" ", Arrays.copyOfRange(args, separator == -1 ? end : end + 1, args.length));
        countries.save(new Country(current.id(), newName, current.kings()));
        sender.sendMessage("§a国「" + current.name() + "」を「" + newName + "」に更新しました。");
    }

    private Country existing(int id) throws SQLException {
        return countries.find(id).orElseThrow(() -> new IllegalArgumentException("存在しない国 ID です: " + id));
    }

    private CountryRepository.CountryName country(String name) throws SQLException {
        return country(countries, name);
    }

    /** Resolves an active country by name, or by legacy numeric ID when it does not collide with another country. */
    static CountryRepository.CountryName country(CountryRepository countries, String name) throws SQLException {
        boolean explicit = name.startsWith("国:");
        if (explicit) name = name.substring(2);
        Integer numericId = explicit ? null : numericId(name);
        CountryRepository.CountryName named = null;
        int matches = 0;
        int exact = 0;
        CountryRepository.CountryName legacy = null;
        for (var country : countries.activeNames()) {
            boolean sameName = country.name().equalsIgnoreCase(name)
                    || (numericId != null && numericId.equals(numericId(country.name())));
            if (sameName) {
                matches++;
                if (country.name().equals(name)) exact++;
                if (named == null || country.name().equals(name)) named = country;
            }
            if (numericId != null && country.id() == numericId) legacy = country;
        }
        if (matches > 1 && exact != 1) throw new IllegalArgumentException("同名の国が重複しています: " + name);
        if (named != null && legacy != null && named.id() != legacy.id()) {
            throw new IllegalArgumentException("国名と別の国のIDが重複しています: " + name);
        }
        if (named != null) return named;
        if (legacy != null) return legacy;
        throw new IllegalArgumentException("存在しない国名です: " + name);
    }

    private static Integer numericId(String name) {
        try {
            return Integer.parseInt(name);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
