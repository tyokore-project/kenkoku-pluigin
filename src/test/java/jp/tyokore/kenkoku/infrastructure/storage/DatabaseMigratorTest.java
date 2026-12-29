package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseMigratorTest {
    @TempDir Path directory;

    @Test void copiesRowsIntoAnEmptyTarget() throws Exception {
        try (var source = JdbcStore.open(directory.resolve("source"));
                var target = JdbcStore.open(directory.resolve("target"))) {
            create(source, "sample");
            insert(source, "sample", 1, "one");
            insert(source, "sample", 2, "two");
            create(target, "sample");

            var report = DatabaseMigrator.copy(source, target);

            assertEquals(new DatabaseMigrator.Report(1, 2, List.of()), report);
            assertEquals(2, count(target, "sample"));
        }
    }

    @Test void refusesANonEmptyTarget() throws Exception {
        try (var source = JdbcStore.open(directory.resolve("source"));
                var target = JdbcStore.open(directory.resolve("target"))) {
            create(source, "sample");
            insert(source, "sample", 1, "one");
            create(target, "sample");
            insert(target, "sample", 9, "nine");

            assertThrows(IllegalStateException.class, () -> DatabaseMigrator.copy(source, target));
            assertEquals(1, count(target, "sample"));
        }
    }

    @Test void refusesATargetOnlyTableWithRows() throws Exception {
        try (var source = JdbcStore.open(directory.resolve("source"));
                var target = JdbcStore.open(directory.resolve("target"))) {
            create(source, "sample");
            create(target, "sample");
            create(target, "extra");
            insert(target, "extra", 1, "one");

            assertThrows(IllegalStateException.class, () -> DatabaseMigrator.copy(source, target));
        }
    }

    @Test void skipsTablesTheTargetDoesNotHave() throws Exception {
        try (var source = JdbcStore.open(directory.resolve("source"));
                var target = JdbcStore.open(directory.resolve("target"))) {
            create(source, "known");
            create(source, "unknown");
            insert(source, "known", 1, "one");
            insert(source, "unknown", 1, "one");
            create(target, "known");

            assertEquals(new DatabaseMigrator.Report(1, 1, List.of("unknown")),
                    DatabaseMigrator.copy(source, target));
        }
    }

    private static void create(JdbcStore store, String table) throws Exception {
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE " + table + " (id INTEGER PRIMARY KEY, name TEXT)");
            }
            return null;
        });
    }

    private static void insert(JdbcStore store, String table, int id, String name) throws Exception {
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO " + table + " (id, name) VALUES (?, ?)")) {
                statement.setInt(1, id);
                statement.setString(2, name);
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static long count(JdbcStore store, String table) throws Exception {
        return store.execute(connection -> {
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
                result.next();
                return result.getLong(1);
            }
        });
    }
}
