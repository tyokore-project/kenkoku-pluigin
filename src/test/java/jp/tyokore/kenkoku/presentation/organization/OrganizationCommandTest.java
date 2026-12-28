package jp.tyokore.kenkoku.presentation.organization;

import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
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
    private final CasteRepository castes = mock(CasteRepository.class);
    private final OrganizationCommand command = new OrganizationCommand(organizations, castes, mock(Logger.class));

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

    @Test void confirmationIsBoundToOnePlayerAndOrganizationAndConsumedOnce() throws Exception {
        var player = mock(Player.class);
        var other = mock(Player.class);
        UUID actor = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        when(other.getUniqueId()).thenReturn(UUID.randomUUID());
        var request = new String[]{"disband", id.toString()};
        var confirm = new String[]{"disband", id.toString(), "confirm"};
        command.onCommand(player, null, "korg", confirm);
        verifyNoInteractions(organizations);
        command.onCommand(player, null, "korg", request);
        command.onCommand(other, null, "korg", confirm);
        command.onCommand(player, null, "korg", new String[]{"disband", UUID.randomUUID().toString(), "confirm"});
        verify(organizations).disband(id, actor, false);
        verify(organizations).memberships(actor);
        verifyNoMoreInteractions(organizations);
        command.onCommand(player, null, "korg", request);
        command.onCommand(player, null, "korg", confirm);
        command.onCommand(player, null, "korg", confirm);
        verify(organizations).disband(id, actor, true);
    }

    @Test void casteCommandsUseTheSenderAndKeepMultiWordNames() throws Exception {
        var player = mock(Player.class);
        UUID actor = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        command.onCommand(player, null, "korg", new String[]{"caste", "7", "define", "2", "New", "Name"});
        verify(castes).define("7", actor, new CasteRepository.Caste(2, "New Name"));
        command.onCommand(player, null, "korg", new String[]{"caste", "7", "show"});
        verify(castes).show("7", actor, actor);
        command.onCommand(player, null, "korg", new String[]{"caste", "7", "set", actor.toString(), "2"});
        verify(castes).assign("7", actor, actor, 2);
        command.onCommand(player, null, "korg", new String[]{"caste", "7", "clear", actor.toString()});
        verify(castes).assign("7", actor, actor, null);
        command.onCommand(player, null, "korg", new String[]{"caste", "7", "define", "bad", "Name"});
        verifyNoMoreInteractions(castes);
    }

    @Test void suggestsOnlyManagedOrganizationsForHostActions() throws Exception {
        var player = mock(Player.class);
        var actor = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        when(organizations.memberships(actor)).thenReturn(List.of(
                new Membership(first, "A", false), new Membership(second, "B", true)));
        assertEquals(List.of("B"), command.onTabComplete(player, null, "korg", new String[]{"add", ""}));
        assertEquals(List.of("A", "B"),
                command.onTabComplete(player, null, "korg", new String[]{"leave", ""}));
    }

    @Test void completesAndExecutesSpacedNamesWithoutIds() throws Exception {
        var player = mock(Player.class);
        var actor = UUID.randomUUID();
        var id = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(actor);
        when(organizations.memberships(actor)).thenReturn(List.of(new Membership(id, "New Club", true)));
        assertEquals(List.of("Club"), command.onTabComplete(player, null, "", new String[]{"leave", "New", "C"}));
        command.onCommand(player, null, "", new String[]{"leave", "New", "Club"});
        verify(organizations).change(id, actor, Change.LEAVE, actor);
        when(castes.targets(actor)).thenReturn(List.of(new CasteRepository.Target("1", "New Town", false)));
        assertEquals(List.of("list", "show"), command.onTabComplete(player, null, "", new String[]{"caste", "New", "Town", ""}));
        command.onCommand(player, null, "", new String[]{"caste", "New", "Town", "show"});
        verify(castes).show("1", actor, actor);
    }
}
