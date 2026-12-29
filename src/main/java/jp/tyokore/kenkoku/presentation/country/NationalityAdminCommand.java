package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.presentation.command.GameError;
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
                case 2 -> List.of("set", "leave").contains(args[0]) ? CommandCompletions.onlinePlayers(sender, args[1]) : List.of();
                default -> args[0].equals("set") ? countryNames(args) : List.of();
            };
        } catch (SQLException e) {
            return List.of();
        }
    }

    private List<String> countryNames(String[] args) throws SQLException {
        return CommandCompletions.words(CountryAdminCommand.labels(countries), args, 2);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return true;
        }
        try {
            if (args.length < 2) throw new IllegalArgumentException();
            UUID player = PlayerTargets.uuid(sender, args[1]);
            switch (args[0]) {
                case "set" -> {
                    if (args.length < 3) throw new IllegalArgumentException();
                    var country = CountryAdminCommand.country(countries,
                            String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
                    nationalities.assign(player, country.id());
                    sender.sendMessage("§a" + PlayerTargets.displayName(player) + " を国「" + country.name() + "」に所属させました。");
                    return true;
                }
                case "leave" -> {
                    if (args.length != 2) throw new IllegalArgumentException();
                    nationalities.leaveRecordingHistory(player, System.currentTimeMillis());
                    sender.sendMessage("§a" + PlayerTargets.displayName(player) + " の所属を解除しました。");
                    return true;
                }
                default -> throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage(e.getMessage() == null
                    ? GameError.usage("/knationality <set|leave> <プレイヤー> [国名]") : GameError.format(e.getMessage()));
        } catch (SQLException e) {
            sender.sendMessage(GameError.format("所属の保存に失敗しました。"));
        }
        return true;
    }
}
