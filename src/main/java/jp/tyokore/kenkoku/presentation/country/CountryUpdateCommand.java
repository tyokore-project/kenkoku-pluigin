package jp.tyokore.kenkoku.presentation.country;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Locale;
import java.util.stream.Collectors;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.infrastructure.country.CountryDefinitionWriter;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import jp.tyokore.kenkoku.presentation.command.CommandCompletions;

/**
 * One country data update: import the country files into the database, or
 * export every active country back to the files as a readable backup.
 */
public final class CountryUpdateCommand implements CommandExecutor, TabCompleter {
    private final NpcReloadService reload;
    private final CountryRepository countries;
    private final CountryDefinitionWriter writer;
    private final Path directory;
    private final String format;

    public CountryUpdateCommand(NpcReloadService reload, CountryRepository countries,
            CountryDefinitionWriter writer, Path directory, String format) {
        this.reload = reload;
        this.countries = countries;
        this.writer = writer;
        this.directory = directory;
        this.format = format;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) return List.of();
        return args.length == 1
                ? CommandCompletions.filter(List.of("import", "export"), args[0]) : List.of();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return true;
        }
        String action = args.length == 0 ? "import" : args[0].toLowerCase(Locale.ROOT);
        if (args.length > 1) action = "invalid";
        try {
            switch (action) {
                case "import" -> {
                    var result = reload.reloadCountries(directory, format);
                    String ids = result.applied().isEmpty() ? ""
                            : "・ID: " + result.applied().stream().map(String::valueOf).collect(Collectors.joining(", "));
                    sender.sendMessage("§a国 更新: 成功 " + result.applied().size() + "件、不正 "
                            + result.failed().size() + "件" + ids);
                }
                case "export" -> {
                    int written = 0;
                    for (var country : countries.all()) {
                        writer.write(directory.resolve(country.id() + CountryDefinitionWriter.extension(format)),
                                country, format);
                        written++;
                    }
                    sender.sendMessage("§a国 書き出し: " + written + "件");
                }
                default -> sender.sendMessage("§c使い方: /countryupdate [import|export]");
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + e.getMessage());
        } catch (IOException | SQLException e) {
            sender.sendMessage("§c国の更新に失敗しました。");
        }
        return true;
    }
}
