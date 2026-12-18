package jp.tyokore.kenkoku.presentation.country;

import java.util.OptionalInt;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.country.NationalityHistoryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NationalityAdminCommandTest {
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final NationalityHistoryRepository history = mock(NationalityHistoryRepository.class);
    private final NationalityAdminCommand command = new NationalityAdminCommand(nationalities, history);
    private final CommandSender sender = mock(CommandSender.class);
    private final UUID player = UUID.randomUUID();

    @Test void requiresPermission() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "1"});

        verifyNoInteractions(nationalities);
        verify(sender).sendMessage(contains("権限"));
    }

    @Test void setsAndClearsMembershipAndRecordsTheHistory() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(nationalities.countryOf(player)).thenReturn(OptionalInt.of(2));

        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "2"});
        command.onCommand(sender, null, "knationality", new String[] {"leave", player.toString()});

        verify(nationalities).assign(player, 2);
        verify(nationalities).leave(player);
        verify(history).record(eq(player), eq(2), anyLong());
    }

    @Test void leavingWithoutAMembershipRecordsNothing() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(nationalities.countryOf(player)).thenReturn(OptionalInt.empty());

        command.onCommand(sender, null, "knationality", new String[] {"leave", player.toString()});

        verify(nationalities).leave(player);
        verifyNoInteractions(history);
    }

    @Test void reportsDuplicatesAndInvalidArguments() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        doThrow(new IllegalArgumentException("Player already belongs to a country"))
                .when(nationalities).assign(player, 2);

        command.onCommand(sender, null, "knationality", new String[] {"set", player.toString(), "2"});
        command.onCommand(sender, null, "knationality", new String[] {"set", "not-a-uuid", "2"});
        command.onCommand(sender, null, "knationality", new String[] {"move"});

        verify(sender).sendMessage(contains("already belongs"));
        verify(sender).sendMessage(contains("使い方"));
    }
}
