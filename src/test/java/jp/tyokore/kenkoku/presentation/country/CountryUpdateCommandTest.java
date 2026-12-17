package jp.tyokore.kenkoku.presentation.country;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.infrastructure.country.CountryDefinitionWriter;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionReader;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CountryUpdateCommandTest {
    @TempDir Path directory;

    private final NpcReloadService reload = mock(NpcReloadService.class);
    private final CountryRepository countries = mock(CountryRepository.class);
    private final CommandSender sender = mock(CommandSender.class);
    private CountryUpdateCommand command;

    @BeforeEach void setUp() {
        command = new CountryUpdateCommand(reload, countries, new CountryDefinitionWriter(), directory, "hocon");
    }

    @Test void requiresPermission() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command.onCommand(sender, null, "countryupdate", new String[] {"export"});

        verifyNoInteractions(reload, countries);
        verify(sender).sendMessage(contains("権限"));
    }

    @Test void importsByDefault() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(reload.reloadCountries(directory, "hocon"))
                .thenReturn(new NpcReloadService.ReloadResult(List.of(3, 4), List.of()));

        command.onCommand(sender, null, "countryupdate", new String[] {});

        verify(sender).sendMessage(contains("成功 2件"));
        verify(sender).sendMessage(contains("ID: 3, 4"));
    }

    @Test void exportsEveryActiveCountry() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var king = UUID.randomUUID();
        when(countries.all()).thenReturn(List.of(new Country(7, "建国", List.of(king))));

        command.onCommand(sender, null, "countryupdate", new String[] {"export"});

        Path file = directory.resolve("7.conf");
        assertTrue(Files.exists(file));
        var root = NpcDefinitionReader.parse(file, NpcDefinitionReader.Format.HOCON);
        assertEquals("建国", root.get("name").unwrapped());
        assertEquals(List.of(king.toString()),
                ((com.typesafe.config.ConfigList) root.get("kings")).stream()
                        .map(value -> value.unwrapped()).toList());
        verify(sender).sendMessage(contains("書き出し: 1件"));
    }

    @Test void showsUsageForUnknownArguments() {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "countryupdate", new String[] {"unknown", "extra"});

        verify(sender).sendMessage(contains("使い方"));
    }
}
