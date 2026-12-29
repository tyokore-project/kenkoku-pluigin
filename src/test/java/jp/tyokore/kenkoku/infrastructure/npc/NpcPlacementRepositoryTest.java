package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.npc.NpcPlacementRepository.Placement;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NpcPlacementRepositoryTest {
    @TempDir Path directory;

    @Test void recordsReloadsAndForgetsPlacements() throws Exception {
        var entity = UUID.randomUUID();
        var other = UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcPlacementRepository(store);
            repository.record(new Placement(7, entity, "world", 10.5, 70, -3.5, 90, 30));
            repository.record(new Placement(8, other, "nether", 1, 2, 3, 0, 0));
        }
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcPlacementRepository(store);
            assertEquals(new Placement(7, entity, "world", 10.5, 70, -3.5, 90, 30),
                    repository.find(entity).orElseThrow());
            assertEquals(2, repository.placements().size());

            repository.record(new Placement(7, entity, "world", 11.5, 70, -3.5, 90, 30));
            assertEquals(11.5, repository.find(entity).orElseThrow().x());

            repository.remove(entity);
            assertTrue(repository.find(entity).isEmpty());
            assertEquals(List.of(other), repository.placements().stream().map(Placement::entity).toList());
        }
    }

    @Test void rejectsInvalidPlacements() {
        var id = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> new Placement(0, id, "world", 0, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Placement(1, id, " ", 0, 0, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Placement(1, id, "world", Double.NaN, 0, 0, 0, 0));
    }
}
