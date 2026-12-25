package jp.tyokore.kenkoku.presentation.country;

import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NationalityAdminCommandTest {
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final CountryRepository countries = mock(CountryRepository.class);
    private final NationalityAdminCommand command = new NationalityAdminCommand(nationalities, countries);

    @org.junit.jupiter.api.BeforeEach void countries() throws Exception {
        when(countries.all()).thenReturn(List.of(new Country(2, "New Town", List.of())));
    }

    @Test void acceptsMultiWordNamesAndRejectsUnknownNames() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "new", "Town"});
        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "Unknown"});
        verify(nationalities).assign(player, 2);
        verifyNoMoreInteractions(nationalities);
        verify(sender).sendMessage(contains("存在しない国名"));
    }
    private final CommandSender sender = mock(CommandSender.class);
    private final UUID player = UUID.randomUUID();

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"7", "007", "+7"})
    void rejectsAmbiguousNumericNameWithoutChangingMembership(String name) throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(countries.all()).thenReturn(List.of(new Country(2, name, List.of()), new Country(7, "East", List.of())));
        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), name});
        verifyNoInteractions(nationalities);
        verify(sender).sendMessage(contains("重複"));
    }

    @Test void acceptsPaddedLegacyIdWhenUnambiguous() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "002"});
        verify(nationalities).assign(player, 2);
    }

    @Test void requiresPermission() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "1"});

        verifyNoInteractions(nationalities);
        verify(sender).sendMessage(contains("権限"));
    }

    @Test void setsAndClearsMembership() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "2"});
        command.onCommand(sender, null, "knationality", new String[] {"leave", player.toString()});

        verify(nationalities).assign(player, 2);
        verify(nationalities).leaveRecordingHistory(eq(player), anyLong());
    }

    @Test void leavingWithoutAMembershipLeavesTheRepositoryInCharge() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "knationality", new String[] {"leave", player.toString()});

        verify(nationalities).leaveRecordingHistory(eq(player), anyLong());
    }

    @Test void reportsDuplicatesAndInvalidArguments() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        doThrow(new IllegalArgumentException("Player already belongs to a country"))
                .when(nationalities).assign(player, 2);

        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "2"});
        try (var bukkit = mockStatic(Bukkit.class)) {
            command.onCommand(sender, null, "knationality", new String[] {"set", "not-a-uuid", "2"});
        }
        command.onCommand(sender, null, "knationality", new String[] {"move"});

        verify(sender).sendMessage(contains("already belongs"));
        verify(sender).sendMessage(contains("使い方"));
        verify(sender).sendMessage(contains("見つかりません"));
    }

    @Test void acceptsNameAndSingleSelectorButRejectsMultiple() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        Player alice = mock(Player.class);
        when(alice.getUniqueId()).thenReturn(player);
        Player bob = mock(Player.class);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(alice, bob));

            command.onCommand(sender, null, "knationality", new String[] {"set", "Alice", "2"});
            command.onCommand(sender, null, "knationality", new String[] {"leave", "@p"});
            command.onCommand(sender, null, "knationality", new String[] {"set", "@a", "3"});
        }
        verify(nationalities).assign(player, 2);
        verify(nationalities).leaveRecordingHistory(eq(player), anyLong());
        verify(nationalities, never()).assign(player, 3);
        verify(sender).sendMessage(contains("1人だけ"));
    }
}
