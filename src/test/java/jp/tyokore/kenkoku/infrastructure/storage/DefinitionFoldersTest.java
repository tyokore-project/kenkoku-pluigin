package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DefinitionFoldersTest {
    @TempDir Path directory;

    @Test void createsEachFolderWithItsTemplateOnlyOnce() throws Exception {
        var folders = DefinitionFolders.create(directory);

        assertEquals(List.of(directory.resolve("npcs"), directory.resolve("trades"), directory.resolve("items"),
                directory.resolve("countries"), directory.resolve("roles")), folders);
        for (String folder : List.of("npcs", "trades", "items", "countries", "roles")) {
            Path template = directory.resolve(folder).resolve("_example.conf");
            assertTrue(Files.isRegularFile(template), folder);
            assertFalse(Files.readString(template).isBlank(), folder);
        }

        Path roleFile = directory.resolve("roles").resolve("roles.conf");
        assertTrue(Files.isRegularFile(roleFile));
        assertFalse(Files.readString(roleFile).isBlank());

        Path edited = directory.resolve("npcs").resolve("_example.conf");
        Files.writeString(edited, "# own notes");
        Files.writeString(roleFile, "# own roles");
        DefinitionFolders.create(directory);
        assertEquals("# own notes", Files.readString(edited));
        assertEquals("# own roles", Files.readString(roleFile));
    }
}
