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
                directory.resolve("countries"), directory.resolve("roles"), directory.resolve("roles/system"),
                directory.resolve("items/system-items")), folders);
        for (String folder : List.of("npcs", "trades", "items", "countries", "roles")) {
            Path template = directory.resolve(folder).resolve("_example.conf");
            assertTrue(Files.isRegularFile(template), folder);
            assertFalse(Files.readString(template).isBlank(), folder);
        }
        for (String file : List.of("wallet.conf", "banknote.conf", "npc_spawn_egg.conf", "country_invitation.conf",
                "country_management.conf", "trade_ticket.conf", "point_register.conf")) {
            Path template = directory.resolve("items/system-items").resolve(file);
            assertTrue(Files.isRegularFile(template), file);
            assertFalse(Files.readString(template).isBlank(), file);
        }
        assertTrue(Files.isRegularFile(directory.resolve("roles/system").resolve("king.conf")));

        Path edited = directory.resolve("npcs").resolve("_example.conf");
        Files.writeString(edited, "# own notes");
        DefinitionFolders.create(directory);
        assertEquals("# own notes", Files.readString(edited));

        // System item definitions are editable too: a restart keeps the edits.
        Path wallet = directory.resolve("items/system-items").resolve("wallet.conf");
        Files.writeString(wallet, "# own wallet");
        DefinitionFolders.create(directory);
        assertEquals("# own wallet", Files.readString(wallet));
    }
}
