package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RoleRepositoryTest {
    @TempDir Path directory;

    @Test void assignsListsRemovesIdempotentlyAndSurvivesReopening() throws Exception {
        var player = UUID.randomUUID();
        var other = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var roles = new RoleRepository(store);
            roles.assign(player, "king");
            roles.assign(player, "king");
            roles.assign(player, "commoner");
            roles.assign(other, "king");
            assertEquals(List.of("commoner", "king"), roles.rolesOf(player));
            assertEquals(3, roles.allAssignments().size());
            assertTrue(roles.allAssignments().contains(new RoleRepository.Assignment(player, "king")));
            roles.remove(player, "king");
            roles.remove(player, "king");
            assertEquals(List.of("commoner"), roles.rolesOf(player));
        }
        try (var store = JdbcStore.open(directory)) {
            var roles = new RoleRepository(store);
            assertEquals(List.of("commoner"), roles.rolesOf(player));
            assertEquals(List.of("king"), roles.rolesOf(other));
        }
    }

    @Test void rejectsBlankRoleId() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var roles = new RoleRepository(store);
            assertThrows(IllegalArgumentException.class, () -> roles.assign(UUID.randomUUID(), " "));
            assertThrows(IllegalArgumentException.class, () -> roles.assign(UUID.randomUUID(), "King"));
            assertThrows(IllegalArgumentException.class, () -> roles.assign(UUID.randomUUID(), "a".repeat(256)));
            assertThrows(IllegalArgumentException.class, () -> roles.remove(UUID.randomUUID(), "a".repeat(256)));
            assertThrows(NullPointerException.class, () -> roles.rolesOf(null));
        }
    }
}
