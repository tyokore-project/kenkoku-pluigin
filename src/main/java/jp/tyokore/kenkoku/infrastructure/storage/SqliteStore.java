package jp.tyokore.kenkoku.infrastructure.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import org.sqlite.JDBC;
import org.sqlite.SQLiteConfig;

public final class SqliteStore implements AutoCloseable {
    private final Connection connection;

    private SqliteStore(Connection connection) {
        this.connection = connection;
    }

    public static SqliteStore open(Path dataDirectory) throws IOException, SQLException {
        Files.createDirectories(dataDirectory);
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        Connection connection = new JDBC().connect("jdbc:sqlite:" + dataDirectory.resolve("kenkoku.db"), config.toProperties());
        return new SqliteStore(connection);
    }

    @FunctionalInterface
    public interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    // One connection is shared; serialize its use and never hand out live results.
    public synchronized <T> T execute(SqlWork<T> work) throws SQLException {
        if (connection.isClosed()) throw new SQLException("Storage is closed");
        return work.run(connection);
    }

    @Override
    public synchronized void close() throws SQLException {
        if (!connection.isClosed()) connection.close();
    }
}
