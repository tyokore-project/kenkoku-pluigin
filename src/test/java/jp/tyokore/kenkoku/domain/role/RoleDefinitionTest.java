package jp.tyokore.kenkoku.domain.role;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoleDefinitionTest {
    @Test void acceptsValidDefinitionAndCopiesPermissions() {
        var source = new LinkedHashSet<>(List.of("kenkoku.role.king", "kenkoku.country.admin"));
        var role = new RoleDefinition("king", "国王", source);
        source.add("extra");
        assertEquals(Set.of("kenkoku.role.king", "kenkoku.country.admin"), role.permissions());
        assertThrows(UnsupportedOperationException.class, () -> role.permissions().add("x"));
    }

    @Test void rejectsInvalidIdsBlankNameAndBlankPermissions() {
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("King", "国王", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("bad id", "国王", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("", "国王", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition(null, "国王", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("king", " ", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("king", null, Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("a".repeat(256), "国王", Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new RoleDefinition("king", "国王", Set.of(" ")));
        assertThrows(NullPointerException.class, () -> new RoleDefinition("king", "国王", null));
    }

    @Test void accepts255CharId() {
        assertEquals(255, new RoleDefinition("a".repeat(255), "国王", Set.of()).id().length());
    }

    @Test void allowsEmptyPermissions() {
        assertTrue(new RoleDefinition("commoner", "平民", Set.of()).permissions().isEmpty());
    }
}
