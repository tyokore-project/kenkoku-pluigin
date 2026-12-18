package jp.tyokore.kenkoku.application.point;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NearbyPointQueryTest {
    @TempDir Path directory;

    @Test void selectsByDistanceWithinTheSameWorldAndDimension() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new TeleportPointRepository(store);
            repository.save(1, point("near", "world", "minecraft:overworld", 3, 0, 0));
            repository.save(2, point("boundary", "world", "minecraft:overworld", 3, 4, 0));
            repository.save(3, point("high", "world", "minecraft:overworld", 0, 10, 0));
            repository.save(4, point("otherWorld", "resource", "minecraft:overworld", 0, 0, 0));
            repository.save(5, point("otherDimension", "world", "minecraft:the_nether", 0, 0, 0));
            var query = new NearbyPointQuery(repository);

            assertEquals(List.of(1, 2), query.nearby("world", "minecraft:overworld", 0, 0, 0, 5)
                    .stream().map(StoredPoint::id).toList());
            assertEquals(List.of(1), query.nearby("world", "minecraft:overworld", 0, 0, 0, 4.9)
                    .stream().map(StoredPoint::id).toList());
            assertEquals(3, query.nearby("world", "minecraft:overworld", 0, 0, 0, 10).size());
            assertThrows(IllegalArgumentException.class,
                    () -> query.nearby("world", "minecraft:overworld", 0, 0, 0, -1));
        }
    }

    private static TeleportPoint point(String name, String world, String dimension, double x, double y, double z) {
        return new TeleportPoint(name, world, dimension, x, y, z, 0, 0, null);
    }
}
