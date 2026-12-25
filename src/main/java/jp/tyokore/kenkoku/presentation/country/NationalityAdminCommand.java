package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import jp.tyokore.kenkoku.presentation.command.PlayerTargets;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** Operator management of one active country membership per player. */
public final class NationalityAdminCommand implements CommandExecutor, TabCompleter {
    private final NationalityRepository nationalities;
    private final CountryRepository countries;

    public NationalityAdminCommand(NationalityRepository nationalities, CountryRepository countries) {
        this.nationalities = nationalities;
        this.countries = countries;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) return List.of();
        try {
            return switch (args.length) {
                case 0 -> List.of();
                case 1 -> CommandCompletions.filter(List.of("set", "leave"), args[0]);
                case 2 -> CommandCompletions.onlinePlayers(sender, args[1]);
                default -> args[0].equals("set") ? countryNames(args) : List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> countryNames(String[] args) throws SQLException {
        String prefix = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
        int offset = prefix.length() - args[args.length - 1].length();
        return countries.activeNames().stream().map(CountryRepository.CountryName::name)
                .filter(name -> name.regionMatches(true, 0, prefix, 0, prefix.length()))
                .map(name -> name.substring(offset)).toList();
    }

    private int countryId(String name) throws SQLException {
        // Preserve numeric arguments used by existing administration scripts.
        Integer numericId;
        try {
            numericId = Integer.parseInt(name);
        } catch (NumberFormatException ignored) {
            numericId = null;
        }
        Integer legacyId = null;
        Integer namedId = null;
        for (var country : countries.activeNames()) {
            if (country.name().equalsIgnoreCase(name)) namedId = country.id();
            if (numericId != null && country.id() == numericId) legacyId = country.id();
        }
        if (namedId != null && legacyId != null && !namedId.equals(legacyId)) {
            throw new IllegalArgumentException("国名と別の国のIDが重複しています: " + name);
        }
        if (namedId != null) return namedId;
        if (legacyId != null) return legacyId;
        throw new IllegalArgumentException("存在しない国名です: " + name);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            if (args.length < 2) throw new IllegalArgumentException();
            UUID player = PlayerTargets.uuid(sender, args[1]);
            switch (args[0]) {
                case "set" -> {
                    if (args.length < 3) throw new IllegalArgumentException();
                    nationalities.assign(player, countryId(String.join(" ", Arrays.copyOfRange(args, 2, args.length))));
                }
                case "leave" -> {
                    if (args.length != 2) throw new IllegalArgumentException();
                    nationalities.leaveRecordingHistory(player, System.currentTimeMillis());
                }
                default -> throw new IllegalArgumentException();
            }
            sender.sendMessage("§a所属を更新しました。");
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + (e.getMessage() == null
                    ? "使い方: /knationality <set|leave> <プレイヤー> [国名]"
                    : e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage("§c所属の保存に失敗しました。");
        }
        return true;
    }
}
