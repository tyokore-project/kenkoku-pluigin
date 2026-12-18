package jp.tyokore.kenkoku.infrastructure.storage;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StorageShutdownTest {
    @TempDir Path directory;

    @Test void waitsForAcceptedWorkAndRefusesNewWork() throws Exception {
        try (var store = JdbcStore.open(directory); var pool = Executors.newFixedThreadPool(2)) {
            var shutdown = new StorageShutdown(store, mock(Logger.class));
            var started = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var completed = new AtomicInteger();
            var work = pool.submit(() -> shutdown.run(connection -> {
                started.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new SQLException(e);
                }
                completed.incrementAndGet();
                return null;
            }));
            started.await();
            var closer = pool.submit((Runnable) shutdown::shutdown);

            assertFalse(closer.isDone(), () -> "closing must wait for the accepted save");
            release.countDown();
            work.get();
            closer.get();

            assertEquals(1, completed.get());
            assertThrows(SQLException.class, () -> shutdown.run(connection -> null));
            assertThrows(SQLException.class, () -> store.execute(connection -> null));
        }
    }

    @Test void closesOnceEvenWhenStoppedTwice() throws Exception {
        JdbcStore store = mock(JdbcStore.class);
        var shutdown = new StorageShutdown(store, mock(Logger.class));
        shutdown.shutdown();
        shutdown.shutdown();
        verify(store, times(1)).close();
    }

    @Test void logsTheCloseFailureAndPendingStatesDistinctly() throws Exception {
        JdbcStore store = mock(JdbcStore.class);
        Logger logger = mock(Logger.class);
        doThrow(new SQLException("close failed")).when(store).close();
        var shutdown = new StorageShutdown(store, logger);

        shutdown.shutdown(List.of(() -> "取引の復旧待ち 2 件", () -> null));

        verify(logger).warning("未解決の状態: 取引の復旧待ち 2 件");
        verify(logger).log(eq(Level.SEVERE), contains("close failed"), any(SQLException.class));
    }
}
