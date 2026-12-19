package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Path;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class NpcDefinitionSchemaTest {
    @TempDir Path directory;

    // Metadata misses the existing column (driver-dependent), so ALTER TABLE hits a duplicate column.
    @Test void duplicateColumnErrorFromAlterIsIgnored() throws Exception {
        try (var real = DriverManager.getConnection("jdbc:sqlite:" + directory.resolve("test.db"))) {
            try (var statement = real.createStatement()) {
                statement.executeUpdate("CREATE TABLE npc_offers (npc_id INTEGER NOT NULL, slot INTEGER NOT NULL,"
                        + " trade_id INTEGER NOT NULL, view_item_id TEXT NOT NULL, view_name TEXT,"
                        + " inline INTEGER NOT NULL, PRIMARY KEY (npc_id, slot))");
            }
            var metaData = mock(DatabaseMetaData.class);
            var empty = mock(ResultSet.class);
            when(empty.next()).thenReturn(false);
            when(metaData.getColumns(any(), any(), any(), any())).thenReturn(empty);
            var connection = spy(real);
            when(connection.getMetaData()).thenReturn(metaData);
            assertDoesNotThrow(() -> NpcDefinitionSchema.create(connection, SqlDialect.SQLITE));
        }
    }

    @Test void classifiesDuplicateColumnErrorsByDialect() {
        assertTrue(NpcDefinitionSchema.isDuplicateColumn(new java.sql.SQLException("Duplicate column name 'view_name'", "42S21", 1060)));
        assertTrue(NpcDefinitionSchema.isDuplicateColumn(new java.sql.SQLException("column \"view_name\" already exists", "42701", 0)));
        assertTrue(NpcDefinitionSchema.isDuplicateColumn(
                new java.sql.SQLException("[SQLITE_ERROR] duplicate column name: view_name", null, 1)));
        var chained = new java.sql.SQLException("failed", "HY000", 0);
        chained.setNextException(new java.sql.SQLException("Duplicate column name 'view_name'", "42S21", 1060));
        assertTrue(NpcDefinitionSchema.isDuplicateColumn(chained));
        assertFalse(NpcDefinitionSchema.isDuplicateColumn(new java.sql.SQLException("permission denied", "42501", 1142)));
        assertFalse(NpcDefinitionSchema.isDuplicateColumn(new java.sql.SQLException("syntax error", "42000", 1064)));
    }
}
