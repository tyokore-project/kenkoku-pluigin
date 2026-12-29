package jp.tyokore.kenkoku.presentation.country;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.infrastructure.country.CountryDefinitionWriter;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.presentation.command.CommandList;
import org.bukkit.command.CommandSender;

/**
 * One country data update: import the country files into the database, or
 * export every active country back to the files as a readable backup.
 * Runs as the /kcountry import and export subcommands.
 */
public final class CountryUpdateCommand {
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

    private final CommandList.Report report = new CommandList.Report("国名", "/kcountry import");

    public void page(CommandSender sender, String number) {
        if (sender.hasPermission(CountryAdminCommand.PERMISSION)) report.show(sender, number);
    }

    public void run(CommandSender sender, String action) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) {
            sender.sendMessage(GameError.format("権限がありません。"));
            return;
        }
        try {
            switch (action) {
                case "import" -> {
                    var result = reload.reloadCountries(directory, format);
                    sender.sendMessage("§a=== 国 更新 ===");
                    sender.sendMessage("§7- 成功: §a" + result.applied().size() + "件");
                    sender.sendMessage("§7- 不正: §c" + result.failed().size() + "件");
                    var names = new java.util.HashMap<Integer, String>();
                    for (var country : countries.activeNames()) names.put(country.id(), country.name());
                    report.publish(sender, result.applied().stream().map(id -> names.getOrDefault(id, "国名不明")).toList());
                }
                case "export" -> {
                    int written = 0;
                    for (var country : countries.all()) {
                        writer.write(directory.resolve(country.id() + CountryDefinitionWriter.extension(format)),
                                country, format);
                        written++;
                    }
                    sender.sendMessage("§a=== 国 書き出し ===");
                    sender.sendMessage("§7書き出し: §a" + written + "件");
                }
                default -> sender.sendMessage(GameError.usage("/kcountry import|export"));
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage(GameError.format(e.getMessage()));
        } catch (IOException | SQLException e) {
            sender.sendMessage(GameError.format("国の更新に失敗しました。"));
        }
    }
}
