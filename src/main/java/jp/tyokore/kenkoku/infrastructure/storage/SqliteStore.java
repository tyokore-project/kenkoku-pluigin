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
    private boolean failed;

    SqliteStore(Connection connection) {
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
        requireOpen();
        return work.run(connection);
    }

    public static final class UncertainTransactionException extends SQLException {
        private UncertainTransactionException(Throwable cause) {
            super("Transaction outcome is uncertain; automatic compensation is unsafe", cause);
        }
    }

    public synchronized <T> T transaction(SqlWork<T> work) throws SQLException {
        requireOpen();
        if (!connection.getAutoCommit()) throw new SQLException("Nested storage transactions are not supported");
        try { connection.setAutoCommit(false); }
        catch (SQLException | RuntimeException | Error failure) {
            closeAfterFailure(failure);
            throw failure;
        }
        T result;
        try {
            result = work.run(connection);
        } catch (SQLException | RuntimeException | Error failure) {
            try { connection.rollback(); }
            catch (SQLException | RuntimeException | Error recovery) {
                failure.addSuppressed(recovery);
                closeAfterFailure(failure);
                throw new UncertainTransactionException(failure);
            }
            try { connection.setAutoCommit(true); }
            catch (SQLException | RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
                closeAfterFailure(failure);
            }
            throw failure;
        }
        try {
            connection.commit();
            connection.setAutoCommit(true);
        } catch (SQLException | RuntimeException | Error failure) {
            closeAfterFailure(failure);
            throw new UncertainTransactionException(failure);
        }
        return result;
    }

    private void requireOpen() throws SQLException {
        if (failed || connection.isClosed()) throw new SQLException("Storage is closed or failed");
    }

    private void closeAfterFailure(Throwable failure) {
        failed = true;
        try { connection.close(); }
        catch (SQLException | RuntimeException | Error cleanup) { failure.addSuppressed(cleanup); }
    }

    @Override
    public synchronized void close() throws SQLException {
        if (!connection.isClosed()) connection.close();
    }
}
