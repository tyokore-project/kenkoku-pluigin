package jp.tyokore.kenkoku.presentation.country;

import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NationalityAdminCommandTest {
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final NationalityAdminCommand command = new NationalityAdminCommand(nationalities);
    private final CommandSender sender = mock(CommandSender.class);
    private final UUID player = UUID.randomUUID();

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
