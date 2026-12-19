package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RoleDefinitionReaderTest {
    @TempDir Path directory;
    private final RoleDefinitionReader reader = new RoleDefinitionReader();

    private RoleDefinitionReader.LoadResult load(String body) throws Exception {
        var file = directory.resolve("roles.conf");
        Files.writeString(file, body);
        return reader.load(file);
    }

    @Test void readsNormalDefinitionsAndDefaultsOmittedPermissions() throws Exception {
        var result = load("""
            roles {
              king {
                name = "国王"
                permissions = ["kenkoku.role.king", "kenkoku.country.admin"]
              }
              commoner { name = "平民" }
            }
            """);
        assertTrue(result.errors().isEmpty(), result.errors().toString());
        assertTrue(result.fileOk());
        assertEquals(Set.of("kenkoku.role.king", "kenkoku.country.admin"),
                result.definitions().get("king").permissions());
        assertEquals("国王", result.definitions().get("king").name());
        assertTrue(result.definitions().get("commoner").permissions().isEmpty());
    }

    @Test void skipsInvalidRolesWithoutStoppingOthers() throws Exception {
        var result = load("""
            roles {
              king { name = "国王" }
              noname { permissions = [] }
              blankname { name = " " }
              King { name = "大文字" }
              "bad id" { name = "空白含む" }
            }
            """);
        assertEquals(Set.of("king"), result.definitions().keySet());
        assertEquals(4, result.errors().size(), result.errors().toString());
    }

    @Test void rejectsInvalidPermissions() throws Exception {
        var notList = load("""
            roles {
              commoner { name = "平民" }
              king {
                name = "国王"
                permissions = "kenkoku.role.king"
              }
            }
            """);
        assertEquals(Set.of("commoner"), notList.definitions().keySet());
        assertFalse(notList.errors().isEmpty());
        assertTrue(notList.errors().stream().anyMatch(e -> e.contains("king")), notList.errors().toString());
        assertTrue(notList.fileOk());

        var blankElement = load("""
            roles {
              commoner { name = "平民" }
              king {
                name = "国王"
                permissions = ["ok", " "]
              }
            }
            """);
        assertEquals(Set.of("commoner"), blankElement.definitions().keySet());
        assertTrue(blankElement.errors().stream().anyMatch(e -> e.contains("king")), blankElement.errors().toString());
        assertTrue(blankElement.fileOk());

        var nonString = load("""
            roles {
              commoner { name = "平民" }
              king {
                name = "国王"
                permissions = [1]
              }
            }
            """);
        assertEquals(Set.of("commoner"), nonString.definitions().keySet());
        assertTrue(nonString.errors().stream().anyMatch(e -> e.contains("king")), nonString.errors().toString());
        assertTrue(nonString.fileOk());
    }

    @Test void missingFileIsEmptyWithOneError() {
        var result = reader.load(directory.resolve("missing.conf"));
        assertTrue(result.definitions().isEmpty());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).contains("missing.conf"));
        assertFalse(result.fileOk());
    }

    @Test void unparseableFileIsEmptyWithError() throws Exception {
        var result = load("roles { king { ");
        assertTrue(result.definitions().isEmpty());
        assertFalse(result.errors().isEmpty());
        assertFalse(result.fileOk());
    }

    @Test void missingRolesObjectIsEmptyWithError() throws Exception {
        var result = load("other { }");
        assertTrue(result.definitions().isEmpty());
        assertFalse(result.errors().isEmpty());
        assertFalse(result.fileOk());
    }
}
