package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SqliteStoreTest {
    @TempDir Path directory;

    @Test void createsDatabaseAndClosesIdempotently() throws Exception {
        SqliteStore store = SqliteStore.open(directory.resolve("data"));
        assertTrue(Files.isRegularFile(directory.resolve("data/kenkoku.db")));
        int value = store.execute(connection -> {
            try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT 1")) {
                return result.getInt(1);
            }
        });
        assertEquals(1, value);
        store.close();
        store.close();
        assertThrows(SQLException.class, () -> store.execute(connection -> 1));
    }

    @Test void rejectsDatabaseConnectionFailure() throws Exception {
        Files.createDirectory(directory.resolve("kenkoku.db"));
        assertThrows(SQLException.class, () -> SqliteStore.open(directory));
    }

    @Test void rejectsInvalidDataDirectory() throws Exception {
        Path file = Files.createFile(directory.resolve("file"));
        assertThrows(java.io.IOException.class, () -> SqliteStore.open(file));
    }
}
