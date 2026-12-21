package jp.tyokore.kenkoku.application.point;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.application.point.PointListService.Entry;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PointListServiceTest {
    @TempDir Path directory;

    private final World world = mock(World.class);
    private final Player player = mock(Player.class);

    @org.junit.jupiter.api.BeforeEach void giveThePlayerAnId() {
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
    }
    private final TeleportService teleports = mock(TeleportService.class);

    @Test void listsNearbyPointsWithTheFeeForEveryone() throws Exception {
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var points = new TeleportPointRepository(store);
            points.save(1, new TeleportPoint("near", "world", "minecraft:overworld", 3, 64, 4, 0, 0, null));
            points.save(2, new TeleportPoint("far", "world", "minecraft:overworld", 100, 64, 0, 0, 0, null));
            var service = new PointListService(new NearbyPointQuery(points), points, teleports, name -> world);

            // Defaults: base 100 + round(5 blocks * 0.5) = 103 for rank 1.
            assertEquals(List.of(new Entry(1, "near", 3, 64, 4, 103)),
                    service.list(player, 10));
            assertEquals(List.of(), service.list(player, 1));
        }
    }

    @Test void selectingReReadsThePointAndUsesTheSharedPath() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var points = new TeleportPointRepository(store);
            points.save(1, new TeleportPoint("near", "world", "minecraft:overworld", 0, 64, 0, 0, 0, null));
            when(teleports.teleport(eq(player), any(TeleportPoint.class), any(Location.class),
                    eq(100L))).thenReturn(TeleportService.Result.TELEPORTED);
            var service = new PointListService(new NearbyPointQuery(points), points, teleports,
                    name -> name.equals("world") ? world : null);

            assertEquals(TeleportService.Result.TELEPORTED, service.select(player, 1).result());

            points.save(1, new TeleportPoint("near", "gone", "minecraft:overworld", 0, 64, 0, 0, 0, null));
            assertEquals(TeleportService.Result.WORLD_NOT_LOADED, service.select(player, 1).result(),
                    () -> "moved world must be validated again");

            points.delete(1);
            assertThrows(IllegalArgumentException.class, () -> service.select(player, 1));
        }
    }
}
