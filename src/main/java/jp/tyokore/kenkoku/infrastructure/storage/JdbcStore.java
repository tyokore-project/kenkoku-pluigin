package jp.tyokore.kenkoku.infrastructure.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Objects;
import org.sqlite.JDBC;
import org.sqlite.SQLiteConfig;

public final class JdbcStore implements AutoCloseable {
    private final Connection connection;
    private final SqlDialect dialect;
    private boolean failed;

    JdbcStore(Connection connection, SqlDialect dialect) {
        this.connection = connection;
        this.dialect = dialect;
    }

    public static JdbcStore open(Path dataDirectory) throws IOException, SQLException {
        return openSqlite("jdbc:sqlite:" + dataDirectory.resolve("kenkoku.db"));
    }

    public static JdbcStore open(DatabaseSettings settings) throws IOException, SQLException {
        Objects.requireNonNull(settings);
        if (settings.driver() == DatabaseSettings.Driver.SQLITE) return openSqlite(settings.url());
        var dialect = settings.driver() == DatabaseSettings.Driver.MYSQL ? SqlDialect.MYSQL : SqlDialect.POSTGRESQL;
        loadDriver(settings.driver());
        return new JdbcStore(DriverManager.getConnection(settings.url(), settings.user(), settings.password()), dialect);
    }

    // Paper can resolve some JDBC drivers from its own libraries, which hides the drivers
    // shaded into this plugin from DriverManager's service lookup. Load ours explicitly.
    private static void loadDriver(DatabaseSettings.Driver driver) throws SQLException {
        String name = driver == DatabaseSettings.Driver.MYSQL
                ? "com.mysql.cj.jdbc.Driver" : "org.postgresql.Driver";
        try {
            Class.forName(name, true, JdbcStore.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new SQLException("JDBC driver not found: " + name, e);
        }
    }

    private static JdbcStore openSqlite(String url) throws IOException, SQLException {
        Path file = Path.of(url.substring("jdbc:sqlite:".length()));
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        SQLiteConfig config = new SQLiteConfig();
        config.enforceForeignKeys(true);
        config.setBusyTimeout(5000);
        config.setSynchronous(SQLiteConfig.SynchronousMode.FULL);
        return new JdbcStore(new JDBC().connect(url, config.toProperties()), SqlDialect.SQLITE);
    }

    public SqlDialect dialect() {
        return dialect;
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
