package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** Operator management of one active country membership per player. */
public final class NationalityAdminCommand implements CommandExecutor, TabCompleter {
    private final NationalityRepository nationalities;
    private final CountryRepository countries;

    public NationalityAdminCommand(NationalityRepository nationalities) {
        this(nationalities, null);
    }

    public NationalityAdminCommand(NationalityRepository nationalities, CountryRepository countries) {
        this.nationalities = nationalities;
        this.countries = countries;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) return List.of();
        // Arg 1 is parsed as a UUID by the executor, so complete online player UUIDs.
        try {
            return switch (args.length) {
                case 1 -> CommandCompletions.filter(List.of("set", "leave"), args[0]);
                case 2 -> CommandCompletions.onlinePlayerIds(args[1]);
                case 3 -> args[0].equals("set") && countries != null ? countryIds(args[2]) : List.of();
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
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        try {
            if (args.length < 2) throw new IllegalArgumentException();
            UUID player = UUID.fromString(args[1]);
            switch (args[0]) {
                case "set" -> {
                    if (args.length != 3) throw new IllegalArgumentException();
                    nationalities.assign(player, Integer.parseInt(args[2]));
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
                    ? "使い方: /knationality <set|leave> <UUID> [国 ID]"
                    : e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage("§c所属の保存に失敗しました。");
        }
        return true;
    }
}
