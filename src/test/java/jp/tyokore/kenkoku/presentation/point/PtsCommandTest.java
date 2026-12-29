package jp.tyokore.kenkoku.presentation.point;

import java.util.List;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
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
    private final CountryRepository countries = mock(CountryRepository.class);
    private final Runnable closeViews = mock(Runnable.class);
    private final PtsCommand command = new PtsCommand(points, countries, closeViews);
    private final Player player = mock(Player.class);

    @Test void numericNameCannotOverwriteTheShorterPoint() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var station = new StoredPoint(3, new TeleportPoint("駅 2", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null));
        when(points.all()).thenReturn(List.of(station));
        command.onCommand(player, null, "pts", new String[]{"駅", "2", "-"});
        verify(points, never()).save(anyInt(), any());
        assertTrue(command.onTabComplete(player, null, "pts", new String[]{"駅"}).contains("「駅 2」"));
        command.onCommand(player, null, "pts", new String[]{"remove", "「駅", "2」"});
        verify(points).find("駅 2");
    }

    @Test void rejectsNegativeFeeBeforeSaving() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        command.onCommand(player, null, "pts", new String[]{"spawn", "-1"});
        verify(player).sendMessage("§c[エラー] §f料金は0以上の整数で指定してください。");
        verify(points, never()).save(anyInt(), any());
    }

    @Test void invalidSelectionDoesNotRevealInternalId() throws Exception {
        var service = mock(jp.tyokore.kenkoku.application.point.PointListService.class);
        when(service.select(player, 37)).thenThrow(new IllegalArgumentException("Unknown point 37"));
        new PointSelection(service).select(player, 37);
        verify(player).sendMessage("§c[エラー] §fそのポイントは選べません。一覧を開き直してください。");
    }

    @Test void requiresPermission() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(false);

        command.onCommand(player, null, "pts", new String[] {"spawn", "10"});

        verifyNoInteractions(points);
        verify(player).sendMessage(contains("権限"));
    }

    @Test void savesWithDimensionFeeAndExistingCountry() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 1.5, 64, -2.5, 90, 30));
        when(points.find("spawn")).thenReturn(Optional.of(new StoredPoint(3,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, 2))));

        command.onCommand(player, null, "pts", new String[] {"spawn", "40"});

        verify(points).save(3, new TeleportPoint("spawn", "world", "minecraft:overworld",
                1.5, 64, -2.5, 90, 30, 2, 40));
        verify(closeViews).run();
    }

    @Test void resolvesTheCountryByNameAndKeepsTheFeeWithADash() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(points.find("spawn")).thenReturn(Optional.of(new StoredPoint(3,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null, 70))));
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(5, "建国")));

        command.onCommand(player, null, "pts", new String[] {"spawn", "-", "建国"});

        verify(points).save(3, new TeleportPoint("spawn", "world", "minecraft:overworld",
                0, 64, 0, 0, 0, 5, 70));
    }

    @Test void rejectsAnUnknownCountryName() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(player.getLocation()).thenReturn(new Location(mock(World.class), 0, 64, 0));
        when(points.find("spawn")).thenReturn(Optional.empty());
        when(countries.activeNames()).thenReturn(List.of());

        command.onCommand(player, null, "pts", new String[] {"spawn", "10", "どこか"});

        verify(points, never()).save(anyInt(), any());
        verify(player).sendMessage(contains("国が見つかりません"));
    }

    @Test void allocatesANewIdForANewPoint() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(points.find("new")).thenReturn(Optional.empty());
        when(points.nextId()).thenReturn(7);

        command.onCommand(player, null, "pts", new String[] {"new", "50"});

        verify(points).save(eq(7), argThat(point -> point.countryId() == null && point.fee() == 50));
    }

    @Test void dashKeepsTheFeeAndClearsTheCountry() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(points.find("spawn")).thenReturn(Optional.of(new StoredPoint(3,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, 2, 70))));

        command.onCommand(player, null, "pts", new String[] {"spawn", "-", "-"});

        verify(points).save(3, new TeleportPoint("spawn", "world", "minecraft:overworld",
                0, 64, 0, 0, 0, null, 70));
    }

    @Test void removesExistingPointsAndReportsMissingOnes() throws Exception {
        when(player.hasPermission(anyString())).thenReturn(true);
        when(points.find("old")).thenReturn(Optional.of(new StoredPoint(4,
                new TeleportPoint("old", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null))));
        when(points.find("ghost")).thenReturn(Optional.empty());

        command.onCommand(player, null, "pts", new String[] {"remove", "old"});
        command.onCommand(player, null, "pts", new String[] {"remove", "ghost"});

        verify(points).delete(4);
        verify(closeViews).run();
        verify(player).sendMessage(contains("見つかりません"));
    }
}
