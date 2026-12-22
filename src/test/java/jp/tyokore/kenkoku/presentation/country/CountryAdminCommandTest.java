package jp.tyokore.kenkoku.presentation.country;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CountryAdminCommandTest {
    private final CountryRepository countries = mock(CountryRepository.class);
    private final CountryService service = mock(CountryService.class);
    private final CountryUpdateCommand update = mock(CountryUpdateCommand.class);
    private final CountryAdminCommand command = new CountryAdminCommand(countries, service, update);
    private final CommandSender sender = mock(CommandSender.class);

    @Test void delegatesImportAndExport() {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kcountry", new String[] {"import"});
        command.onCommand(sender, null, "kcountry", new String[] {"export"});
        command.onCommand(sender, null, "kcountry", new String[] {"import", "extra"});

        verify(update).run(sender, "import");
        verify(update).run(sender, "export");
        verify(update, times(2)).run(any(), anyString());
        verify(sender).sendMessage(contains("使い方"));
    }

    @Test void acceptsImportAndExportInAnyCase() {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kcountry", new String[] {"IMPORT"});
        command.onCommand(sender, null, "kcountry", new String[] {"Export"});

        verify(update).run(sender, "import");
        verify(update).run(sender, "export");
    }

    @Test void deletesACountryThroughTheService() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kcountry", new String[] {"delete", "1"});

        verify(service).delete(1);
        verify(sender).sendMessage(contains("削除"));
        verify(sender, never()).sendMessage(contains("更新"));
    }

    @Test void rejectsNonNumericIdsWithoutLeakingTheExceptionMessage() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kcountry", new String[] {"delete", "abc"});
        command.onCommand(sender, null, "kcountry", new String[] {"create", "abc", "国"});

        verify(service, never()).delete(anyInt());
        verify(countries, never()).save(any());
        verify(sender, times(2)).sendMessage(argThat((String message) -> message.contains("整数")
                && !message.contains("For input string")));
    }

    @Test void requiresPermission() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command.onCommand(sender, null, "kcountry", new String[] {"create", "1", "建国"});

        verifyNoInteractions(countries);
        verify(sender).sendMessage(contains("権限"));
    }

    @Test void createsAndRenamesCountries() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var king = UUID.randomUUID();
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "旧名", List.of(king))));

        command.onCommand(sender, null, "kcountry", new String[] {"create", "2", "隣国"});
        command.onCommand(sender, null, "kcountry", new String[] {"rename", "1", "新名"});

        verify(countries).save(new Country(2, "隣国", List.of()));
        verify(countries).save(new Country(1, "新名", List.of(king)));
    }

    @Test void rejectsDuplicatesAndMissingTargets() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var king = UUID.randomUUID();
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of(king))));
        when(countries.find(99)).thenReturn(Optional.empty());
        doThrow(new java.sql.SQLException("duplicate")).when(countries).save(new Country(3, "建国", List.of()));

        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "1", king.toString()});
        command.onCommand(sender, null, "kcountry", new String[] {"king", "remove", "1", UUID.randomUUID().toString()});
        command.onCommand(sender, null, "kcountry", new String[] {"rename", "99", "名前"});
        command.onCommand(sender, null, "kcountry", new String[] {"create", "3", "建国"});

        verify(countries, never()).save(argThat(country -> country.kings().size() > 1));
        verify(sender).sendMessage(contains("既に国王"));
        verify(sender).sendMessage(contains("国王ではありません"));
        verify(sender).sendMessage(contains("存在しない国"));
        verify(sender).sendMessage(contains("保存に失敗"));
    }

    @Test void kingAcceptsNameAndSingleSelectorButRejectsMultiple() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of())));
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(kingId);
        Player bob = mock(Player.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(alice, bob));

            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "1", "@a"});
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "1", "Alice"});
        }
        verify(countries, times(1)).save(new Country(1, "建国", List.of(kingId)));
        verify(sender).sendMessage(contains("1人だけ"));

        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of(kingId))));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
            command.onCommand(sender, null, "kcountry", new String[] {"king", "remove", "1", "@p"});
        }
        verify(countries).save(new Country(1, "建国", List.of()));
    }
}
