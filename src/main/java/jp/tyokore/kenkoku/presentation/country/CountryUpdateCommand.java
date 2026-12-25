package jp.tyokore.kenkoku.presentation.country;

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

    public void run(CommandSender sender, String action) {
        if (!sender.hasPermission(CountryAdminCommand.PERMISSION)) {
            sender.sendMessage("§c権限がありません。");
            return;
        }
        try {
            switch (action) {
                case "import" -> {
                    var result = reload.reloadCountries(directory, format);
                    sender.sendMessage("§a=== 国 更新 ===");
                    sender.sendMessage("§7- 成功: §a" + result.applied().size() + "件");
                    sender.sendMessage("§7- 不正: §c" + result.failed().size() + "件");
                    if (!result.applied().isEmpty()) {
                        var names = new java.util.ArrayList<String>();
                        for (int id : result.applied()) {
                            names.add(countries.findAny(id).map(country -> country.name()).orElse(String.valueOf(id)));
                        }
                        CommandList.section(sender, "国名", names);
                    }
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
                default -> sender.sendMessage("§c使い方: /kcountry import|export");
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + e.getMessage());
        } catch (IOException | SQLException e) {
            sender.sendMessage("§c国の更新に失敗しました。");
        }
    }
}
