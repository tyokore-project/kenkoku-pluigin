package jp.tyokore.kenkoku.presentation.organization;

import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Change;
import jp.tyokore.kenkoku.infrastructure.organization.OrganizationRepository.Membership;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OrganizationCommandTest {
    private final OrganizationRepository organizations = mock(OrganizationRepository.class);
    private final OrganizationCommand command = new OrganizationCommand(organizations, mock(Logger.class));

    @Test void onlyPlayersCanCreateAndLeaveUsesTheSender() throws Exception {
        var player = mock(Player.class);
        var actor = UUID.randomUUID();
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        var create = new String[] {"create", "New", "Club"};
        command.onCommand(mock(CommandSender.class), null, "korg", create);
        verifyNoInteractions(organizations);
        command.onCommand(player, null, "korg", create);
        verify(organizations).create(actor, "New Club");
        assertFalse(command.onCommand(player, null, "korg", new String[] {"leave", id.toString(), "other"}));
        command.onCommand(player, null, "korg", new String[] {"leave", id.toString()});
        verify(organizations).change(id, actor, Change.LEAVE, actor);
        verifyNoMoreInteractions(organizations);
    }

    @Test void suggestsOnlyManagedOrganizationsForHostActions() throws Exception {
        var player = mock(Player.class);
        var actor = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        when(organizations.memberships(actor)).thenReturn(List.of(
                new Membership(first, "A", false), new Membership(second, "B", true)));
        assertEquals(List.of(second.toString()), command.onTabComplete(player, null, "korg", new String[]{"add", ""}));
        assertEquals(List.of(first.toString(), second.toString()),
                command.onTabComplete(player, null, "korg", new String[]{"leave", ""}));
    }
}
