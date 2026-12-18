package jp.tyokore.kenkoku.presentation.point;

import java.util.Optional;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PtsCommandTest {
    private final TeleportPointRepository points = mock(TeleportPointRepository.class);
    private final PtsCommand command = new PtsCommand(points);
    private final Player player = mock(Player.class);

    @Test void requiresPermission() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);

        command.onCommand(player, null, "pts", new String[] {"spawn"});

        verifyNoInteractions(points);
        verify(player).sendMessage(contains("権限"));
    }

    @Test void savesWithDimensionCountryAndExistingId() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 1.5, 64, -2.5, 90, 30));
        when(points.find("spawn")).thenReturn(Optional.of(new StoredPoint(3,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null))));

        command.onCommand(player, null, "pts", new String[] {"spawn", "2"});

        verify(points).save(3, new TeleportPoint("spawn", "world", "minecraft:overworld",
                1.5, 64, -2.5, 90, 30, 2));
    }

    @Test void allocatesANewIdForANewPoint() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(points.find("new")).thenReturn(Optional.empty());
        when(points.nextId()).thenReturn(7);

        command.onCommand(player, null, "pts", new String[] {"new"});

        verify(points).save(eq(7), argThat(point -> point.countryId() == null));
    }

    @Test void removesExistingPointsAndReportsMissingOnes() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(points.find("old")).thenReturn(Optional.of(new StoredPoint(4,
                new TeleportPoint("old", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null))));
        when(points.find("ghost")).thenReturn(Optional.empty());

        command.onCommand(player, null, "pts", new String[] {"remove", "old"});
        command.onCommand(player, null, "pts", new String[] {"remove", "ghost"});

        verify(points).delete(4);
        verify(player).sendMessage(contains("見つかりません"));
    }
}
