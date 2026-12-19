package jp.tyokore.kenkoku.application.role;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.role.RoleDefinitionReader;
import jp.tyokore.kenkoku.infrastructure.role.RoleRepository;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoleServiceTest {
    private final RoleRepository repository = mock(RoleRepository.class);
    private final Logger logger = mock(Logger.class);
    private final UUID player = UUID.randomUUID();
    private final RoleService service = new RoleService(repository, Map.of(
            "king", new RoleDefinition("king", "国王", Set.of("kenkoku.role.king", "kenkoku.country.admin")),
            "commoner", new RoleDefinition("commoner", "平民", Set.of())), logger);

    @Test void assignsAndRemovesKnownRolesOnly() throws Exception {
        service.assign(player, "king");
        verify(repository).assign(player, "king");
        service.remove(player, "king");
        verify(repository).remove(player, "king");

        assertThrows(IllegalArgumentException.class, () -> service.assign(player, "ghost"));
        verify(repository, never()).assign(player, "ghost");
        // A role deleted from definitions can still be removed (orphans are never auto-deleted).
        service.remove(player, "ghost");
        verify(repository).remove(player, "ghost");
    }

    @Test void listsDefinitionsAndPlayerRoles() throws Exception {
        when(repository.rolesOf(player)).thenReturn(List.of("king"));
        assertEquals(Set.of("king", "commoner"), service.definitions().keySet());
        assertEquals(List.of("king"), service.rolesOf(player));
        assertTrue(service.find("king").isPresent());
        assertTrue(service.find("ghost").isEmpty());
    }

    @Test void permissionsAreUnionOfDefinedRolesAndOrphansWarnWithoutDeletion() throws Exception {
        when(repository.rolesOf(player)).thenReturn(List.of("king", "ghost-role"));
        var permissions = service.permissionsOf(player);
        assertEquals(Set.of("kenkoku.role.king", "kenkoku.country.admin"), permissions);
        verify(logger).warning(contains("ghost-role"));
        verify(repository, never()).remove(any(), eq("ghost-role"));
    }

    @Test void reloadReplacesDefinitionsLogsReaderErrorsAndWarnsOrphans() throws Exception {
        when(repository.allAssignments()).thenReturn(List.of(
                new RoleRepository.Assignment(player, "king"),
                new RoleRepository.Assignment(player, "retired")));
        assertTrue(service.reloadFrom(new RoleDefinitionReader.LoadResult(
                Map.of("king", new RoleDefinition("king", "国王", Set.of())), List.of("bad role entry"), true)));
        verify(logger).warning(contains("bad role entry"));
        verify(logger).warning(contains("retired"));
        assertEquals(Set.of("king"), service.definitions().keySet());
        verify(repository, never()).remove(any(), any());
    }

    @Test void failedReloadKeepsOldDefinitionsAndReturnsFalse() throws Exception {
        assertFalse(service.reloadFrom(new RoleDefinitionReader.LoadResult(
                Map.of(), List.of("roles.conf: parse error"), false)));
        verify(logger).warning(contains("parse error"));
        assertEquals(Set.of("king", "commoner"), service.definitions().keySet());
        verify(repository, never()).allAssignments();
    }
}
