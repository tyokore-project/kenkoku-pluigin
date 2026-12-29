package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints.Result;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MyPointCommandTest {
    private static final UUID ACTOR = UUID.fromString("3f9c1e2a-0000-4000-8000-000000000001");

    private final PlayerPoints points = mock(PlayerPoints.class);
    private final Runnable closeViews = mock(Runnable.class);
    private final MyPointCommand command = new MyPointCommand(points, closeViews);
    private final Player player = mock(Player.class);
    private final StoredPoint spawn = point(7, "spawn", 1, 64, -2, 40);
    private final StoredPoint station = point(8, "駅 2", 0, 64, 0, 0);

    private static StoredPoint point(int id, String name, double x, double y, double z, long fee) {
        return new StoredPoint(id, new TeleportPoint(name, "world", "minecraft:overworld", x, y, z, 0, 0, 5, fee));
    }

    private void own(StoredPoint... stored) throws Exception {
        when(player.getUniqueId()).thenReturn(ACTOR);
        when(points.owned(ACTOR)).thenReturn(List.of(stored));
    }

    private void atCurrentLocation() {
        var world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getLocation()).thenReturn(new Location(world, 10.5, 70, -3.5, 90, 15));
    }

    @Test void listsOwnPointsOnePerLineWithPagingAndEmptyGuide() throws Exception {
        var many = new ArrayList<StoredPoint>();
        for (int i = 1; i <= 11; i++) many.add(point(i, "p" + i, i, 64, 0, i));
        when(player.getUniqueId()).thenReturn(ACTOR);
        when(points.owned(ACTOR)).thenReturn(many);

        command.onCommand(player, null, "mypoint", new String[] {"list", "2"});

        verify(player).sendMessage(contains("自分のポイント (2/2)"));
        verify(player).sendMessage("§7- §fp11: §a(11, 64, 0) §7料金: §a11 G");
        verify(player).sendMessage(contains("/mypoint list <1〜2>"));

        when(points.owned(ACTOR)).thenReturn(List.of());
        command.onCommand(player, null, "mypoint", new String[] {"list"});
        verify(player).sendMessage("§7- なし");
        verify(closeViews, never()).run();
    }

    @Test void showsInfoByNameWithoutInternalId() throws Exception {
        own(spawn);

        command.onCommand(player, null, "mypoint", new String[] {"info", "spawn"});

        verify(player).sendMessage(contains("ポイント spawn の情報"));
        verify(player).sendMessage(contains("ワールド:"));
        verify(player).sendMessage(contains("(1, 64, -2)"));
        verify(player).sendMessage(contains("料金:"));
        verify(player, never()).sendMessage(contains("#7"));
        verifyNoMoreInteractions(closeViews);
    }

    @Test void rejectsPointsThatAreNotOwnAndBlankNames() throws Exception {
        own(spawn);

        command.onCommand(player, null, "mypoint", new String[] {"delete", "他人の拠点"});
        command.onCommand(player, null, "mypoint", new String[] {"info", "「」"});

        verify(points, never()).delete(any(), any());
        verify(player, times(2)).sendMessage(startsWith("§c[エラー] §f"));
        verify(player).sendMessage(contains("見つかりません"));
        verify(player).sendMessage(contains("ポイント名を指定してください"));
        verify(closeViews, never()).run();
    }

    @Test void movesToCurrentLocationWithNullCountryAndKeepsFee() throws Exception {
        own(spawn);
        atCurrentLocation();
        when(points.move(eq(ACTOR), eq(spawn), any())).thenReturn(Result.OK);

        command.onCommand(player, null, "mypoint", new String[] {"move", "spawn"});

        verify(points).move(ACTOR, spawn, new TeleportPoint("spawn", "world", "minecraft:overworld",
                10.5, 70, -3.5, 90, 15, null, 40));
        verify(closeViews).run();
        verify(player).sendMessage(contains("移設しました"));
    }

    @Test void deniedMoveIsReportedAsCancelledAndViewsStayOpen() throws Exception {
        own(spawn);
        atCurrentLocation();
        when(points.move(eq(ACTOR), eq(spawn), any())).thenReturn(Result.DENIED);

        command.onCommand(player, null, "mypoint", new String[] {"move", "spawn"});

        verify(player).sendMessage("§c[エラー] §f権限がありません。操作をキャンセルしました。");
        verify(closeViews, never()).run();
    }

    @Test void renamesQuotedAndSpaceNamesAndRejectsBlankNewName() throws Exception {
        own(station);
        when(points.rename(eq(ACTOR), eq(station), eq("新しい駅"))).thenReturn(Result.OK);

        command.onCommand(player, null, "mypoint", new String[] {"rename", "「駅", "2」", "新しい駅"});
        verify(points).rename(ACTOR, station, "新しい駅");
        verify(closeViews).run();

        command.onCommand(player, null, "mypoint", new String[] {"rename", "駅", "2", "「」"});
        verify(points, times(1)).rename(any(), any(), anyString());
        verify(player).sendMessage(contains("新しいポイント名を指定"));
    }

    @Test void setsFeeWithinRangeAndRejectsAmbiguousUnquotedNames() throws Exception {
        var shortName = point(3, "駅", 0, 0, 0, 0);
        own(shortName, station);
        when(points.fee(eq(ACTOR), eq(station), eq(100L))).thenReturn(Result.OK);
        when(points.fee(eq(ACTOR), eq(station), eq(1_000_000L))).thenReturn(Result.OK);

        // Unquoted "駅 2" could be the short point plus a fee, so it is rejected.
        command.onCommand(player, null, "mypoint", new String[] {"fee", "駅", "2", "100"});
        verify(points, never()).fee(any(), any(), anyLong());
        verify(player).sendMessage(contains("区別できません"));

        command.onCommand(player, null, "mypoint", new String[] {"fee", "「駅", "2」", "100"});
        command.onCommand(player, null, "mypoint", new String[] {"fee", "「駅", "2」", "1000000"});

        verify(points).fee(ACTOR, station, 100L);
        verify(points).fee(ACTOR, station, 1_000_000L);
        verify(closeViews, times(2)).run();
    }

    @Test void rejectsOutOfRangeAndNonNumericFees() throws Exception {
        own(spawn);

        command.onCommand(player, null, "mypoint", new String[] {"fee", "spawn", "-1"});
        command.onCommand(player, null, "mypoint", new String[] {"fee", "spawn", "1000001"});
        command.onCommand(player, null, "mypoint", new String[] {"fee", "spawn", "abc"});

        verify(points, never()).fee(any(), any(), anyLong());
        verify(player, times(3)).sendMessage(startsWith("§c[エラー] §f"));
        verify(closeViews, never()).run();
    }

    @Test void deletesOwnPointAndClosesViews() throws Exception {
        own(spawn);
        when(points.delete(ACTOR, spawn)).thenReturn(Result.OK);

        command.onCommand(player, null, "mypoint", new String[] {"delete", "spawn"});

        verify(points).delete(ACTOR, spawn);
        verify(closeViews).run();
        verify(player).sendMessage(contains("削除しました"));
    }

    @Test void registerAndUnknownOrMissingArgumentsShowUsage() throws Exception {
        when(player.getUniqueId()).thenReturn(ACTOR);

        command.onCommand(player, null, "mypoint", new String[] {"register", "spawn"});
        command.onCommand(player, null, "mypoint", new String[] {"info"});
        command.onCommand(player, null, "mypoint", new String[] {});

        verify(points, never()).register(any(), any());
        verify(player, times(3)).sendMessage(startsWith("§e[使い方] §f/mypoint "));
        verify(closeViews, never()).run();
    }

    @Test void consoleIsRejectedWithoutTouchingPoints() throws Exception {
        var console = mock(CommandSender.class);

        command.onCommand(console, null, "mypoint", new String[] {"list"});

        verify(console).sendMessage("§c[エラー] §fゲーム内で実行してください。");
        verifyNoInteractions(points, closeViews);
        assertTrue(command.onTabComplete(console, null, "mypoint", new String[] {""}).isEmpty());
    }

    @Test void completesSubcommandsAndOwnPointNamesPerArgument() throws Exception {
        own(spawn, station);

        assertEquals(List.of("list"), command.onTabComplete(player, null, "mypoint", new String[] {"li"}));
        assertFalse(command.onTabComplete(player, null, "mypoint", new String[] {""}).contains("register"));
        assertEquals(List.of("spawn", "「駅 2」"), command.onTabComplete(player, null, "mypoint", new String[] {"info", ""}));
        assertTrue(command.onTabComplete(player, null, "mypoint", new String[] {"info", "駅"}).contains("「駅 2」"));
        // After a complete point name the fee / new name positions are free text.
        assertEquals(List.of("「spawn」", "「駅 2」"), command.onTabComplete(player, null, "mypoint", new String[] {"fee", ""}));
        assertTrue(command.onTabComplete(player, null, "mypoint", new String[] {"fee", "「spawn」", "1"}).isEmpty());
        assertTrue(command.onTabComplete(player, null, "mypoint", new String[] {"rename", "spawn", ""}).isEmpty());
        assertEquals(List.of("1"), command.onTabComplete(player, null, "mypoint", new String[] {"list", ""}));
    }

    @Test void readFailureAndUncertainOutcomeAreDistinguished() throws Exception {
        when(player.getUniqueId()).thenReturn(ACTOR);
        when(points.owned(ACTOR)).thenThrow(new SQLException("boom"));

        command.onCommand(player, null, "mypoint", new String[] {"list"});

        verify(player).sendMessage("§c[エラー] §fポイントの取得に失敗しました。");

        reset(points);
        own(spawn);
        var uncertain = mock(JdbcStore.UncertainTransactionException.class);
        when(points.delete(ACTOR, spawn)).thenThrow(uncertain);

        command.onCommand(player, null, "mypoint", new String[] {"delete", "spawn"});

        verify(player).sendMessage("§c[エラー] §f処理結果が未確定です。再実行せず運営に確認してください。");
        verify(closeViews, never()).run();
    }
}
