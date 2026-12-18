package jp.tyokore.kenkoku.infrastructure.storage;

import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ends storage use in one order: refuse new work, report the states that are
 * still unresolved, then close the connection once. Because {@link JdbcStore}
 * serializes its operations, closing waits for an accepted save to finish, so
 * its result is known before the connection is gone.
 * Guarantees on a normal stop: completed saves are confirmed and pending
 * entries are logged. On a crash nothing after the last confirmed save is
 * guaranteed.
 */
public final class StorageShutdown {
    @FunctionalInterface
    public interface PendingReport {
        /** Describes an unresolved state, or returns null when there is none. */
        String describe() throws SQLException;
    }

    private final JdbcStore store;
    private final Logger logger;
    private final AtomicBoolean stopped = new AtomicBoolean();

    public StorageShutdown(JdbcStore store, Logger logger) {
        this.store = Objects.requireNonNull(store);
        this.logger = Objects.requireNonNull(logger);
    }

    public boolean isStopped() {
        return stopped.get();
    }

    /** Runs work unless the shutdown has started. */
    public <T> T run(JdbcStore.SqlWork<T> work) throws SQLException {
        if (stopped.get()) throw new SQLException("Storage is shutting down");
        return store.execute(work);
    }

    public void shutdown() {
        shutdown(List.of());
    }

    /** Stops accepting work, logs unresolved states, and closes the connection once. */
    public void shutdown(List<PendingReport> pendingReports) {
        if (!stopped.compareAndSet(false, true)) return;
        for (PendingReport report : pendingReports) {
            try {
                String description = report.describe();
                if (description != null) logger.warning("未解決の状態: " + description);
            } catch (SQLException | RuntimeException e) {
                logger.log(Level.WARNING, "Failed to read pending state", e);
            }
        }
        try {
            store.close();
            logger.info("Storage closed");
        } catch (SQLException e) {
            logger.log(Level.SEVERE, "Storage close failed; the last saves may be unconfirmed", e);
        }
    }
}
