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

    private Path roles() throws Exception {
        return Files.createDirectories(directory.resolve("roles"));
    }

    private void write(String name, String body) throws Exception {
        Files.writeString(roles().resolve(name), body);
    }

    @Test void readsOneRolePerFileAndSkipsExamples() throws Exception {
        write("king.conf", """
            id = "king"
            name = "国王"
            permissions = ["kenkoku.role.king", "kenkoku.country.admin"]
            """);
        write("commoner.conf", """
            id = "commoner"
            name = "平民"
            """);
        write("_example.conf", """
            id = "example"
            name = "例"
            """);

        var result = reader.load(roles());

        assertTrue(result.errors().isEmpty(), result.errors().toString());
        assertTrue(result.fileOk());
        assertEquals(Set.of("king", "commoner"), result.definitions().keySet());
        assertEquals("国王", result.definitions().get("king").name());
        assertEquals(Set.of("kenkoku.role.king", "kenkoku.country.admin"),
                result.definitions().get("king").permissions());
        assertTrue(result.definitions().get("commoner").permissions().isEmpty());
    }

    @Test void isolatesInvalidFilesWithoutStoppingOthers() throws Exception {
        write("king.conf", "id = \"king\"\nname = \"国王\"\n");
        write("noname.conf", "id = \"noname\"\n");
        write("blankname.conf", "id = \"blank\"\nname = \" \"\n");
        write("upper.conf", "id = \"King\"\nname = \"大文字\"\n");
        write("badid.conf", "id = \"bad id\"\nname = \"空白\"\n");
        write("broken.conf", "id = ");

        var result = reader.load(roles());

        assertEquals(Set.of("king"), result.definitions().keySet());
        assertEquals(5, result.errors().size(), result.errors().toString());
        assertTrue(result.fileOk());
    }

    @Test void rejectsInvalidPermissions() throws Exception {
        write("commoner.conf", "id = \"commoner\"\nname = \"平民\"\n");
        write("king.conf", "id = \"king\"\nname = \"国王\"\npermissions = \"kenkoku.role.king\"\n");
        var notList = reader.load(roles());
        assertEquals(Set.of("commoner"), notList.definitions().keySet());
        assertTrue(notList.errors().stream().anyMatch(e -> e.contains("king.conf")),
                notList.errors().toString());
        assertTrue(notList.fileOk());

        write("king.conf", "id = \"king\"\nname = \"国王\"\npermissions = [\"ok\", \" \"]\n");
        assertEquals(Set.of("commoner"), reader.load(roles()).definitions().keySet());

        write("king.conf", "id = \"king\"\nname = \"国王\"\npermissions = [1]\n");
        assertEquals(Set.of("commoner"), reader.load(roles()).definitions().keySet());
    }

    @Test void rejectsDuplicateIdsAcrossFiles() throws Exception {
        write("a.conf", "id = \"king\"\nname = \"国王\"\n");
        write("b.conf", "id = \"king\"\nname = \"別名\"\n");

        var result = reader.load(roles());

        assertEquals(Set.of("king"), result.definitions().keySet());
        assertEquals(1, result.errors().size(), result.errors().toString());
        assertTrue(result.errors().get(0).contains("duplicate"), result.errors().get(0));
    }

    @Test void rejectsUnknownFields() throws Exception {
        write("king.conf", "id = \"king\"\nname = \"国王\"\ntitle = \"x\"\n");

        var result = reader.load(roles());

        assertTrue(result.definitions().isEmpty());
        assertFalse(result.errors().isEmpty());
    }

    @Test void expandsTheLegacyRolesObjectIntoOneDefinitionPerEntry() throws Exception {
        write("roles.conf", """
            roles {
              king {
                name = "国王"
                permissions = ["kenkoku.role.king"]
              }
              commoner {
                name = "平民"
              }
            }
            """);

        var result = reader.load(roles());

        assertTrue(result.errors().isEmpty(), result.errors().toString());
        assertTrue(result.fileOk());
        assertEquals(Set.of("king", "commoner"), result.definitions().keySet());
        assertEquals("国王", result.definitions().get("king").name());
        assertEquals(Set.of("kenkoku.role.king"), result.definitions().get("king").permissions());
        assertTrue(result.definitions().get("commoner").permissions().isEmpty());
    }

    @Test void isolatesInvalidLegacyRolesAndKeepsValidOnes() throws Exception {
        write("roles.conf", """
            roles {
              king { name = "国王" }
              noname { permissions = ["x"] }
              "Bad" { name = "大文字" }
              broken = "text"
            }
            """);

        var result = reader.load(roles());

        assertEquals(Set.of("king"), result.definitions().keySet());
        assertEquals(3, result.errors().size(), result.errors().toString());
        assertTrue(result.errors().stream().allMatch(e -> e.contains("roles.conf")), result.errors().toString());
        assertTrue(result.fileOk());
    }

    @Test void missingDirectoryIsEmptyWithOneError() {
        var result = reader.load(directory.resolve("missing"));

        assertTrue(result.definitions().isEmpty());
        assertEquals(1, result.errors().size());
        assertTrue(result.errors().get(0).contains("missing"));
        assertFalse(result.fileOk());
    }

    @Test void readsTheLegacyFileWhateverItsExtension() throws Exception {
        write("king.conf", "id = \"king\"\nname = \"国王\"\n");
        Path legacy = Files.createDirectories(directory.resolve("legacy")).resolve("roles.backup");
        Files.writeString(legacy, """
            roles {
              commoner { name = "平民" }
            }
            """);

        var result = reader.load(roles(), legacy);

        assertTrue(result.errors().isEmpty(), result.errors().toString());
        assertTrue(result.fileOk());
        assertEquals(Set.of("king", "commoner"), result.definitions().keySet());
        assertEquals("平民", result.definitions().get("commoner").name());
    }

    @Test void doesNotReadTheLegacyFileTwiceWhenItIsInTheDirectory() throws Exception {
        write("roles.conf", """
            roles {
              king { name = "国王" }
            }
            """);

        var result = reader.load(roles(), roles().resolve("roles.conf"));

        assertTrue(result.errors().isEmpty(), result.errors().toString());
        assertEquals(Set.of("king"), result.definitions().keySet());
    }

    @Test void emptyDirectoryIsOk() throws Exception {
        var result = reader.load(roles());

        assertTrue(result.definitions().isEmpty());
        assertTrue(result.errors().isEmpty());
        assertTrue(result.fileOk());
    }
}
