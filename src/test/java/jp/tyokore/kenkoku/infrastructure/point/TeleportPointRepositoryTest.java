package jp.tyokore.kenkoku.infrastructure.point;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class TeleportPointRepositoryTest {
    @TempDir Path directory;

    private final TeleportPoint spawn = new TeleportPoint("spawn", "world", "minecraft:overworld",
            10.5, 64, -3.5, 90, 30, null);
    private final TeleportPoint netherPortal = new TeleportPoint("nether", "world_nether", "minecraft:the_nether",
            10.5, 64, -3.5, 0, 0, 2);

    @Test void savesUpdatesDeletesAndSurvivesReopening() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new TeleportPointRepository(store);
            repository.save(1, spawn);
            repository.save(2, netherPortal);
        }
        try (var store = JdbcStore.open(directory)) {
            var repository = new TeleportPointRepository(store);
            assertEquals(new StoredPoint(1, spawn), repository.find(1).orElseThrow());
            assertEquals(new StoredPoint(2, netherPortal), repository.find("nether").orElseThrow());
            assertEquals(2, repository.all().size());

            var moved = new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 70, 0, 0, 0, 1);
            repository.save(1, moved);
            assertEquals(moved, repository.find(1).orElseThrow().point());

            repository.delete(1);
            assertTrue(repository.find(1).isEmpty());
            assertEquals(List.of(2), repository.all().stream().map(StoredPoint::id).toList());
        }
    }

    @Test void rejectsDuplicateNamesAndIds() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new TeleportPointRepository(store);
            repository.save(1, spawn);
            assertThrows(SQLException.class, () -> repository.save(2,
                    new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null)));
            assertThrows(IllegalArgumentException.class, () -> repository.save(0, spawn));
        }
    }

    @Test void migratesLegacyPointsAndSerializesRegistration() throws Exception {
        try (var first = JdbcStore.open(directory); var second = JdbcStore.open(directory)) {
            new jp.tyokore.kenkoku.infrastructure.country.NationalityRepository(first);
            var wallet = new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(first);
            var actor = java.util.UUID.randomUUID();
            wallet.set(actor, 2000);
            var old = new TeleportPointRepository(first);
            old.save(2, netherPortal);
            first.execute(c -> c.createStatement().executeUpdate("ALTER TABLE teleport_points DROP COLUMN owner_uuid"));
            var a = new PlayerPointRepository(first, new TeleportPointRepository(first), 1000, 5);
            var b = new PlayerPointRepository(second, new TeleportPointRepository(second), 1000, 5);
            assertEquals(netherPortal, old.find(2).orElseThrow().point());
            assertEquals(PlayerPoints.Result.DENIED, a.delete(actor, old.find(2).orElseThrow()));
            first.execute(c -> c.createStatement().executeUpdate(
                    "CREATE TRIGGER reject_point BEFORE INSERT ON teleport_points BEGIN SELECT RAISE(ABORT,'test'); END"));
            assertThrows(SQLException.class, () -> a.register(actor, spawn));
            assertEquals(2000, wallet.get(actor));
            first.execute(c -> c.createStatement().executeUpdate("DROP TRIGGER reject_point"));
            try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var x = pool.submit(() -> a.register(actor, spawn));
                var y = pool.submit(() -> b.register(actor, spawn));
                assertEquals(java.util.Set.of(PlayerPoints.Result.OK, PlayerPoints.Result.DUPLICATE),
                        java.util.Set.of(x.get(), y.get()));
            }
            assertEquals(1, b.owned(actor).size());
            assertEquals(1000, wallet.get(actor));
        }
    }
}
