package jp.tyokore.kenkoku.application.point;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.application.point.PointListService.Entry;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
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

    /** Two nearby points so the farther one is rank 2 and costs more than a fresh rank-1 calculation. */
    private PointListService twoRankService(JdbcStore store, TeleportService.Result result) throws Exception {
        var points = new TeleportPointRepository(store);
        points.save(1, new TeleportPoint("near", "world", "minecraft:overworld", 3, 64, 0, 0, 0, null));
        points.save(2, new TeleportPoint("far", "world", "minecraft:overworld", 10, 64, 0, 0, 0, null));
        when(teleports.teleport(eq(player), any(TeleportPoint.class), any(Location.class), anyLong()))
                .thenReturn(result);
        return new PointListService(new NearbyPointQuery(points), points, teleports, name -> world);
    }

    @Test void keepsTheShownFeeWhenTheTeleportFails() throws Exception {
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var service = twoRankService(store, TeleportService.Result.INSUFFICIENT_BALANCE);
            var entries = service.list(player, 50, NpcFileDefinition.Option.EMPTY);
            long farFee = entries.get(1).fee();

            assertEquals(TeleportService.Result.INSUFFICIENT_BALANCE, service.select(player, 2).result());
            assertEquals(TeleportService.Result.INSUFFICIENT_BALANCE, service.select(player, 2).result());

            var fees = ArgumentCaptor.forClass(Long.class);
            verify(teleports, times(2)).teleport(eq(player), any(TeleportPoint.class), any(Location.class),
                    fees.capture());
            assertEquals(List.of(farFee, farFee), fees.getAllValues(),
                    "a retry must charge the fee that was shown");
        }
    }

    @Test void rejectsAPointThatWasNotShown() throws Exception {
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var service = twoRankService(store, TeleportService.Result.TELEPORTED);
            // Radius 5 shows only the near point.
            service.list(player, 5, NpcFileDefinition.Option.EMPTY);

            assertThrows(IllegalArgumentException.class, () -> service.select(player, 2));
            verify(teleports, never()).teleport(any(), any(), any(), anyLong());
        }
    }

    @Test void forgettingAPlayerDropsTheShownListAndOption() throws Exception {
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var service = twoRankService(store, TeleportService.Result.TELEPORTED);
            var option = new NpcFileDefinition.Option(null, null, 500L, null, null);
            var entries = service.list(player, 50, option);
            long farShown = entries.get(1).fee();

            service.forget(player.getUniqueId());
            assertEquals(TeleportService.Result.TELEPORTED, service.select(player, 2).result());

            var fees = ArgumentCaptor.forClass(Long.class);
            verify(teleports).teleport(eq(player), any(TeleportPoint.class), any(Location.class),
                    fees.capture());
            long fresh = TeleportPricing.from(NpcFileDefinition.Option.EMPTY)
                    .fee(new Location(world, 0, 64, 0), new Location(world, 10, 64, 0), 1, 0);
            assertEquals(fresh, fees.getValue(),
                    "after forgetting, the fee is calculated as for a fresh list");
            assertNotEquals(farShown, fees.getValue());
        }
    }

    @Test void discardsTheShownListAfterTeleporting() throws Exception {
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var service = twoRankService(store, TeleportService.Result.TELEPORTED);
            var entries = service.list(player, 50, NpcFileDefinition.Option.EMPTY);
            long farShown = entries.get(1).fee();

            assertEquals(TeleportService.Result.TELEPORTED, service.select(player, 1).result());
            assertEquals(TeleportService.Result.TELEPORTED, service.select(player, 2).result());

            var fees = ArgumentCaptor.forClass(Long.class);
            verify(teleports, times(2)).teleport(eq(player), any(TeleportPoint.class), any(Location.class),
                    fees.capture());
            long farCharged = fees.getAllValues().get(1);
            long farFresh = TeleportPricing.from(NpcFileDefinition.Option.EMPTY)
                    .fee(new Location(world, 0, 64, 0), new Location(world, 10, 64, 0), 1, 0);
            assertEquals(farFresh, farCharged,
                    "after a successful teleport the list is gone and the fee is recalculated");
            assertNotEquals(farShown, farCharged);
        }
    }

    @Test void keepsBothPartsOfTheQuoteWhenTheDestinationFeeChanges() throws Exception {
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        try (var store = JdbcStore.open(directory)) {
            var points = new TeleportPointRepository(store);
            points.save(1, new TeleportPoint("near", "world", "minecraft:overworld", 0, 64, 0, 0, 0, null, 50));
            var service = new PointListService(new NearbyPointQuery(points), points, teleports, name -> world);
            service.list(player, 10, NpcFileDefinition.Option.EMPTY);
            points.save(1, new TeleportPoint("near", "world", "minecraft:overworld", 1, 64, 0, 0, 0, 2, 900));
            assertThrows(IllegalArgumentException.class, () -> service.select(player, 1));
            verifyNoInteractions(teleports);
            points.save(1, new TeleportPoint("near", "world", "minecraft:overworld", 0, 64, 0, 0, 0, 2, 900));
            service.select(player, 1);
            verify(teleports).teleport(eq(player), any(), any(), eq(150L), eq(50L));
        }
    }
}
