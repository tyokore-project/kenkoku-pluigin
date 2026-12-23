package jp.tyokore.kenkoku.presentation.country;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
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
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final RoleService roles = mock(RoleService.class);
    private final RolePermissionApplier applier = mock(RolePermissionApplier.class);
    private final CountryAdminCommand command =
            new CountryAdminCommand(countries, service, update, nationalities, roles, applier);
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

        command.onCommand(sender, null, "kcountry", new String[] {"delete", "1"});

        verify(service).delete(1);
        verify(sender).sendMessage(contains("削除"));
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
        when(countries.all()).thenReturn(List.of(country(1, "建国", king)));
        doThrow(new java.sql.SQLException("duplicate")).when(countries).save(new Country(3, "建国", List.of()));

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
        when(countries.all()).thenReturn(List.of(country(1, "建国")));
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(kingId);
        Player bob = mock(Player.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(alice, bob));

            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", "@a"});
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", "Alice"});
        }
        verify(countries, times(1)).save(new Country(1, "建国", List.of(kingId)));
        verify(sender).sendMessage(contains("1人だけ"));

        when(countries.all()).thenReturn(List.of(country(1, "建国", kingId)));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
            command.onCommand(sender, null, "kcountry", new String[] {"king", "remove", "建国", "@p"});
        }
        verify(countries).save(new Country(1, "建国", List.of()));
    }

    @Test void kingAddByNameRegistersNationalityAndKingRole() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(kingId);
        when(countries.all()).thenReturn(List.of(country(1, "建国")));
        when(nationalities.countryOf(kingId)).thenReturn(OptionalInt.empty());
        when(roles.find("king")).thenReturn(Optional.of(new RoleDefinition("king", "国王", Set.of("kenkoku.role.king"))));
        when(applier.apply(alice)).thenReturn(true);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.getPlayer(kingId)).thenReturn(alice);
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", "Alice"});
        }

        verify(countries).save(country(1, "建国", kingId));
        verify(nationalities).assign(kingId, 1);
        verify(roles).assign(kingId, "king");
        verify(applier).apply(alice);
    }

    @Test void kingAddDoesNotRegisterANationalityTwice() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        when(countries.all()).thenReturn(List.of(country(1, "建国")));
        when(nationalities.countryOf(kingId)).thenReturn(OptionalInt.of(1));
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayer(kingId)).thenReturn(null);
            command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", kingId.toString()});
        }

        verify(countries).save(country(1, "建国", kingId));
        verify(nationalities, never()).assign(any(), anyInt());
    }

    @Test void kingAddRejectsAPlayerWhoBelongsToAnotherCountry() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        when(countries.all()).thenReturn(List.of(country(1, "建国")));
        when(countries.find(2)).thenReturn(Optional.of(country(2, "秋津")));
        when(nationalities.countryOf(kingId)).thenReturn(OptionalInt.of(2));

        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", kingId.toString()});

        verify(countries, never()).save(any());
        verify(nationalities, never()).assign(any(), anyInt());
        verify(roles, never()).assign(any(), anyString());
        verify(sender).sendMessage(argThat((String message) -> message.contains("秋津")
                && message.contains("先に所属を解除")));
    }

    @Test void kingAddSucceedsWithAWarningWhenTheKingRoleIsUndefined() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID kingId = UUID.randomUUID();
        when(countries.all()).thenReturn(List.of(country(1, "建国")));
        when(nationalities.countryOf(kingId)).thenReturn(OptionalInt.empty());
        when(roles.find("king")).thenReturn(Optional.empty());

        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "建国", kingId.toString()});

        verify(countries).save(country(1, "建国", kingId));
        verify(roles, never()).assign(any(), anyString());
        verify(applier, never()).apply(any());
        verify(sender).sendMessage(argThat((String message) -> message.contains("king") && message.contains("定義")));
    }

    @Test void kingRejectsAnUnknownCountryName() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(countries.all()).thenReturn(List.of(country(1, "建国")));

        command.onCommand(sender, null, "kcountry", new String[] {"king", "add", "無い国", UUID.randomUUID().toString()});

        verify(countries, never()).save(any());
        verify(sender).sendMessage(argThat((String message) -> message.contains("存在しない国名")));
    }
}
