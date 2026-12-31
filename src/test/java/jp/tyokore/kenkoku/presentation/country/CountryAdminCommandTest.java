package jp.tyokore.kenkoku.presentation.country;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.presentation.role.RolePermissionApplier;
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
    private final RoleService roles = mock(RoleService.class);
    private final RolePermissionApplier applier = mock(RolePermissionApplier.class);
    private final CountryAdminCommand command =
            new CountryAdminCommand(countries, service, update, roles, applier, player -> {});
    private final CommandSender sender = mock(CommandSender.class);

    private static Country country(int id, String name, UUID... kings) {
        return new Country(id, name, List.of(kings));
    }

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
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));

        command.onCommand(sender, null, "kcountry", new String[] {"delete", "1"});

        verify(service).delete(1);
        verify(sender).sendMessage(argThat((String message) -> message.contains("建国") && message.contains("削除")));
        verify(sender, never()).sendMessage(contains("更新"));
    }

    @Test void rejectsTheRemovedItemSubcommand() {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kcountry", new String[] {"item", "Alice"});

        verify(sender).sendMessage(contains("使い方"));
    }

    @Test void rejectsNonNumericIdsWithoutLeakingTheExceptionMessage() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kcountry", new String[] {"delete", "abc"});
        command.onCommand(sender, null, "kcountry", new String[] {"create", "abc", "国"});

        verify(service, never()).delete(anyInt());
        verify(countries, never()).save(any());
        verify(sender).sendMessage(contains("存在しない国名"));
        verify(sender).sendMessage(argThat((String message) -> message.contains("整数")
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
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "旧名")));

        command.onCommand(sender, null, "kcountry", new String[] {"create", "2", "隣国"});
        command.onCommand(sender, null, "kcountry", new String[] {"rename", "1", "新名"});

        verify(countries).create(2, "隣国");
        verify(countries).save(new Country(1, "新名", List.of(king)));
        verify(sender).sendMessage(contains("隣国"));
        verify(sender).sendMessage(argThat((String message) -> message.contains("旧名") && message.contains("新名")));
    }

    @Test void renameAndDeleteAcceptMultiWordNamesAndLegacyIds() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var king = UUID.randomUUID();
        when(countries.activeNames()).thenReturn(List.of(
                new CountryRepository.CountryName(1, "New Town"),
                new CountryRepository.CountryName(2, "East")));
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "New Town", List.of(king))));
        when(countries.find(2)).thenReturn(Optional.of(new Country(2, "East", List.of())));

        command.onCommand(sender, null, "kcountry", new String[] {"rename", "New", "Town", "Capitol"});
        command.onCommand(sender, null, "kcountry", new String[] {"rename", "2", "West"});
        command.onCommand(sender, null, "kcountry", new String[] {"delete", "New", "Town"});
        command.onCommand(sender, null, "kcountry", new String[] {"delete", "2"});

        verify(countries).save(new Country(1, "Capitol", List.of(king)));
        verify(countries).save(new Country(2, "West", List.of()));
        verify(service).delete(1);
        verify(service).delete(2);
        verify(sender, times(2)).sendMessage(contains("New Town"));
    }

    @Test void renameSeparatorInsideCountryCannotRenameAnotherCountry() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "A"),
                new CountryRepository.CountryName(2, "A -- B")));
        command.onCommand(sender, null, "kcountry", new String[]{"rename", "A", "--", "B", "C"});
        verify(countries, never()).save(any());
        when(countries.find(2)).thenReturn(java.util.Optional.of(new Country(2, "A -- B", List.of())));
        command.onCommand(sender, null, "kcountry", new String[]{"rename", "「A", "--", "B」", "C"});
        verify(countries).save(new Country(2, "C", List.of()));
    }

    @Test void exactNameWinsButUnknownCaseIsAmbiguous() throws Exception {
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "East"),
                new CountryRepository.CountryName(2, "east")));
        assertEquals(2, CountryAdminCommand.country(countries, "east").id());
        assertThrows(IllegalArgumentException.class, () -> CountryAdminCommand.country(countries, "EAST"));
    }

    @Test void numericCountryHasAnExecutableName() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(2, "7"),
                new CountryRepository.CountryName(7, "East")));
        assertEquals(List.of("国:7", "East"), command.onTabComplete(sender, null, "kcountry", new String[]{"delete", ""}));
        command.onCommand(sender, null, "kcountry", new String[]{"delete", "国:7"});
        verify(service).delete(2);
    }

    @Test void rejectsAmbiguousCountryTargetsWithoutChangingAnything() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        when(countries.activeNames()).thenReturn(List.of(
                new CountryRepository.CountryName(2, "7"),
                new CountryRepository.CountryName(7, "East")));

        command.onCommand(sender, null, "kcountry", new String[] {"rename", "7", "West"});
        command.onCommand(sender, null, "kcountry", new String[] {"delete", "007"});
        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "7", kingId.toString()});

        verify(countries, never()).save(any());
        verify(countries, never()).addKing(anyInt(), any(), anyBoolean());
        verifyNoInteractions(service);
        verify(sender, times(3)).sendMessage(contains("重複"));

        clearInvocations(sender);
        when(countries.activeNames()).thenReturn(List.of(
                new CountryRepository.CountryName(1, "Same"),
                new CountryRepository.CountryName(2, "Same")));
        command.onCommand(sender, null, "kcountry", new String[] {"delete", "Same"});
        verifyNoInteractions(service);
        verify(sender).sendMessage(contains("重複"));
    }

    @Test void completesCountryNamesIncludingSpacesForRenameDeleteAndKing() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(countries.activeNames()).thenReturn(List.of(
                new CountryRepository.CountryName(1, "New Town"),
                new CountryRepository.CountryName(2, "East")));

        assertEquals(List.of("New Town", "East"),
                command.onTabComplete(sender, null, "kcountry", new String[] {"rename", ""}));
        assertEquals(List.of("Town"),
                command.onTabComplete(sender, null, "kcountry", new String[] {"delete", "New", "T"}));
        assertEquals(List.of("East"),
                command.onTabComplete(sender, null, "kcountry", new String[] {"rename", "e"}));
        assertEquals(List.of("New Town", "East"),
                command.onTabComplete(sender, null, "kcountry", new String[] {"king", "add", ""}));
        assertEquals(List.of("New Town"),
                command.onTabComplete(sender, null, "kcountry", new String[] {"king", "add", "New"}));
        assertEquals(List.of(),
                command.onTabComplete(sender, null, "kcountry", new String[] {"create", ""}));
    }

    @Test void rejectsDuplicatesAndMissingTargets() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var king = UUID.randomUUID();
        when(countries.find(1)).thenReturn(Optional.of(new Country(1, "建国", List.of(king))));
        when(countries.find(99)).thenReturn(Optional.empty());
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));
        doThrow(new IllegalArgumentException("既に国王です。")).when(countries).addKing(eq(1), eq(king), anyBoolean());
        doThrow(new IllegalArgumentException("国王ではありません。")).when(countries).removeKing(eq(1), any());
        doThrow(new java.sql.SQLException("duplicate")).when(countries).create(3, "建国");

        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", king.toString()});
        command.onCommand(sender, null, "kcountry", new String[] {"king", "remove", "建国", UUID.randomUUID().toString()});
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
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(kingId);
        Player bob = mock(Player.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(alice, bob));

            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", "@a"});
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", "Alice"});
        }
        verify(countries).addKing(1, kingId, false);
        verify(sender).sendMessage(contains("1人だけ"));

        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
            command.onCommand(sender, null, "kcountry", new String[] {"king", "remove", "建国", "@p"});
        }
        verify(countries).removeKing(1, kingId);
    }

    @Test void kingAddByNameRegistersNationalityAndKingRole() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(kingId);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));
        when(roles.find("king")).thenReturn(Optional.of(new RoleDefinition("king", "国王", Set.of("kenkoku.role.king"))));
        when(applier.apply(alice)).thenReturn(true);
        when(alice.getName()).thenReturn("Alice");
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.getPlayer(kingId)).thenReturn(alice);
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", "Alice"});
        }

        verify(countries).addKing(1, kingId, true);
        verify(applier).apply(alice);
        verify(sender).sendMessage(argThat((String message) -> message.contains("建国") && message.contains("Alice")));
    }

    @Test void removesKingFromMultiWordCountryAndRefreshesOnlinePermissions() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID id = UUID.randomUUID();
        var player = mock(Player.class);
        when(player.getName()).thenReturn("Bob");
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "New Town")));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
            command.onCommand(sender, null, "kcountry", new String[] {"king", "remove", "New", "Town", id.toString()});
        }
        verify(countries).removeKing(1, id);
        verify(applier).apply(player);
        verify(applier).detach(player);
        verify(sender).sendMessage(argThat((String message) -> message.contains("一時解除") && message.contains("Bob")));
        verify(sender).sendMessage(argThat((String message) -> message.contains("New Town") && message.contains("Bob")));
    }

    @Test void kingAddSucceedsWithAWarningWhenTheKingRoleIsUndefined() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));
        when(roles.find("king")).thenReturn(Optional.empty());

        try (var bukkit = mockStatic(Bukkit.class)) {
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", kingId.toString()});
        }

        verify(countries).addKing(1, kingId, false);
        verify(roles, never()).assign(any(), anyString());
        verify(applier, never()).apply(any());
        verify(sender).sendMessage(argThat((String message) -> message.contains("king") && message.contains("定義")));
    }

    @Test void kingRejectsAnUnknownCountryName() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "建国")));

        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "無い国", UUID.randomUUID().toString()});

        verify(countries, never()).save(any());
        verify(sender).sendMessage(argThat((String message) -> message.contains("存在しない国名")));
    }
}
