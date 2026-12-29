package jp.tyokore.kenkoku.presentation.point;

import java.sql.SQLException;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.point.PlayerPoints;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PointRegistrationMenuTest {
    private final UUID actor = UUID.randomUUID();
    private final PlayerPoints points = mock(PlayerPoints.class);
    private final Runnable closeViews = mock(Runnable.class);
    private final Logger logger = mock(Logger.class);
    private final Player player = mock(Player.class);
    private final PlayerInventory bag = mock(PlayerInventory.class);
    private final ItemStack held = mock(ItemStack.class);
    private final PointRegistrationMenu menu =
            new PointRegistrationMenu(points, 500, closeViews, logger);

    PointRegistrationMenuTest() throws Exception {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        when(world.getKey()).thenReturn(NamespacedKey.minecraft("overworld"));
        when(player.getUniqueId()).thenReturn(actor);
        when(player.isOnline()).thenReturn(true);
        when(player.getInventory()).thenReturn(bag);
        when(player.getLocation()).thenReturn(new Location(world, 1.5, 64, -2.5, 90f, 15f));
        when(bag.getSize()).thenReturn(1);
        when(bag.getItem(0)).thenReturn(held);
        when(held.getAmount()).thenReturn(2);
    }

    @Test void rejectsNegativePrice() {
        assertThrows(IllegalArgumentException.class,
                () -> new PointRegistrationMenu(points, -1, closeViews, logger));
    }

    @Test void successHoldsOneItemAndRegistersCurrentLocation() throws Exception {
        var remaining = mock(ItemStack.class);
        when(held.clone()).thenReturn(remaining);
        when(points.register(eq(actor), any())).thenReturn(PlayerPoints.Result.OK);

        boolean registered;
        try (var ids = mockStatic(ItemIdentity.class)) {
            ids.when(() -> ItemIdentity.get(held)).thenReturn("point_register");
            registered = menu.confirm(player, " 自宅 ");
        }

        assertTrue(registered);
        var order = inOrder(bag, points, closeViews, player, remaining);
        order.verify(remaining).setAmount(1);
        order.verify(bag).setItem(0, remaining);
        var captured = ArgumentCaptor.forClass(TeleportPoint.class);
        order.verify(points).register(eq(actor), captured.capture());
        var point = captured.getValue();
        assertEquals("自宅", point.name());
        assertEquals("world", point.world());
        assertEquals("minecraft:overworld", point.dimension());
        assertEquals(1.5, point.x());
        assertEquals(64, point.y());
        assertEquals(-2.5, point.z());
        assertEquals(90f, point.yaw());
        assertEquals(15f, point.pitch());
        assertNull(point.countryId());
        assertEquals(0, point.fee());
        order.verify(closeViews).run();
        order.verify(player).sendMessage("§aポイント '自宅' を登録しました（料金 500 G）");
        verify(bag, never()).setItem(0, held);
    }

    @Test void knownFailureReturnsTheHeldItem() throws Exception {
        var remaining = mock(ItemStack.class);
        when(held.clone()).thenReturn(remaining);
        when(points.register(eq(actor), any())).thenReturn(PlayerPoints.Result.DUPLICATE);

        boolean registered;
        try (var ids = mockStatic(ItemIdentity.class)) {
            ids.when(() -> ItemIdentity.get(held)).thenReturn("point_register");
            registered = menu.confirm(player, "自宅");
        }

        assertFalse(registered);
        var order = inOrder(bag, points);
        order.verify(bag).setItem(0, remaining);
        order.verify(points).register(eq(actor), any());
        order.verify(bag).setItem(0, held);
        verify(player).sendMessage("§c[エラー] §f同じ名前のポイントがあります。別の名前を指定してください。");
        verify(closeViews, never()).run();
    }

    @Test void sqlFailureReturnsTheHeldItem() throws Exception {
        var remaining = mock(ItemStack.class);
        when(held.clone()).thenReturn(remaining);
        var failure = new SQLException("boom");
        when(points.register(eq(actor), any())).thenThrow(failure);

        boolean registered;
        try (var ids = mockStatic(ItemIdentity.class)) {
            ids.when(() -> ItemIdentity.get(held)).thenReturn("point_register");
            registered = menu.confirm(player, "自宅");
        }

        assertFalse(registered);
        verify(bag).setItem(0, remaining);
        verify(bag).setItem(0, held);
        verify(logger).log(Level.SEVERE, "Point registration failed", failure);
        verify(player).sendMessage("§c[エラー] §fポイントの登録に失敗しました。");
    }

    @Test void uncertainFailureKeepsTheItemHeldForReconciliation() throws Exception {
        when(held.getAmount()).thenReturn(1);
        when(points.register(eq(actor), any()))
                .thenThrow(JdbcStore.UncertainTransactionException.class);

        boolean registered;
        try (var ids = mockStatic(ItemIdentity.class)) {
            ids.when(() -> ItemIdentity.get(held)).thenReturn("point_register");
            registered = menu.confirm(player, "自宅");
        }

        assertFalse(registered);
        verify(bag).setItem(0, null);
        verify(bag, never()).setItem(0, held);
        verify(logger).severe(contains("reconciliation"));
        verify(logger).severe(contains(actor.toString()));
        verify(player).sendMessage("§c[エラー] §f登録結果が未確定です。再操作せず運営に連絡してください。");
    }

    @Test void blankNameIsRejectedWithoutTouchingInventory() throws Exception {
        assertFalse(menu.confirm(player, "  "));
        verify(player).sendMessage("§c[エラー] §fポイント名を入力してください。");
        verifyNoInteractions(points);
        verify(bag, never()).setItem(anyInt(), any());
    }

    @Test void missingItemIsRecheckedAtConfirm() throws Exception {
        when(bag.getItem(0)).thenReturn(null);

        assertFalse(menu.confirm(player, "自宅"));

        verify(player).sendMessage("§c[エラー] §fポイント登録券を持っていません。");
        verifyNoInteractions(points);
    }
}
