package jp.tyokore.kenkoku.presentation.country;

import java.sql.SQLException;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.NationalityHistoryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** Operator management of one active country membership per player. */
public final class NationalityAdminCommand implements CommandExecutor {
    private final NationalityRepository nationalities;
    private final NationalityHistoryRepository history;

    public NationalityAdminCommand(NationalityRepository nationalities, NationalityHistoryRepository history) {
        this.nationalities = nationalities;
        this.history = history;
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
                    var current = nationalities.countryOf(player);
                    if (current.isPresent()) history.record(player, current.getAsInt(), System.currentTimeMillis());
                    nationalities.leave(player);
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
