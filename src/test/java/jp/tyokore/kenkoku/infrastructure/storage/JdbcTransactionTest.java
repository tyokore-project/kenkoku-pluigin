package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import org.sqlite.JDBC;
import org.junit.jupiter.api.Test;
import static jp.tyokore.kenkoku.infrastructure.storage.SqlDialect.SQLITE;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.AdditionalAnswers.delegatesTo;

class JdbcTransactionTest {
    @TempDir Path directory;

    private void create(JdbcStore store) throws Exception {
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("CREATE TABLE sample(value INTEGER)");
                statement.executeUpdate("INSERT INTO sample VALUES (1)");
            }
            return null;
        });
    }
    private int read(JdbcStore store) throws Exception {
        return store.execute(connection -> {
            try (var statement = connection.createStatement(); var result = statement.executeQuery("SELECT value FROM sample")) {
                return result.getInt(1);
            }
        });
    }
    private void update(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) { statement.executeUpdate("UPDATE sample SET value = 9"); }
    }

    @Test void commitsWorkAndConfirmsRollbackBeforePropagatingFailure() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            create(store);
            store.transaction(connection -> { update(connection); return null; });
            assertEquals(9, read(store));
            assertThrows(SQLException.class, () -> store.transaction(connection -> {
                try (var statement = connection.createStatement()) { statement.executeUpdate("UPDATE sample SET value = 20"); }
                throw new SQLException("failed before commit");
            }));
            assertEquals(9, read(store));
        }
    }

    @Test void commitFailuresAreUncertainWhetherOrNotTheCommitAlreadyPersisted() throws Exception {
        for (boolean unchecked : new boolean[]{false, true}) {
        for (boolean afterCommit : new boolean[]{false, true}) {
            Path data = Files.createDirectory(directory.resolve(afterCommit + "-" + unchecked));
            Connection actual = new JDBC().connect("jdbc:sqlite:" + data.resolve("kenkoku.db"), new Properties());
            Connection boundary = mock(Connection.class, delegatesTo(actual));
            try (var store = new JdbcStore(boundary, SQLITE)) {
                create(store);
                doAnswer(call -> {
                    if (afterCommit) actual.commit();
                    if (unchecked) throw new IllegalStateException("commit outcome not acknowledged");
                    throw new SQLException("commit outcome not acknowledged");
                }).when(boundary).commit();
                assertThrows(JdbcStore.UncertainTransactionException.class, () -> store.transaction(connection -> { update(connection); return null; }));
                assertThrows(SQLException.class, () -> store.execute(connection -> 1));
            }
            try (var reopened = JdbcStore.open(data)) { assertEquals(afterCommit ? 9 : 1, read(reopened)); }
        }
        }
    }

    @Test void failedRollbackDoesNotPretendThatCompensationIsSafe() throws Exception {
        Connection actual = new JDBC().connect("jdbc:sqlite:" + directory.resolve("kenkoku.db"), new Properties());
        Connection boundary = mock(Connection.class, delegatesTo(actual));
        try (var store = new JdbcStore(boundary, SQLITE)) {
            create(store);
            doThrow(new SQLException("rollback failed")).when(boundary).rollback();
            assertThrows(JdbcStore.UncertainTransactionException.class, () -> store.transaction(connection -> {
                update(connection);
                throw new SQLException("write failed");
            }));
            assertThrows(SQLException.class, () -> store.execute(connection -> 1));
        }
    }
}
