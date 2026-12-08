package jp.tyokore.kenkoku.application.trade;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import static jp.tyokore.kenkoku.infrastructure.item.TestItems.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TradeInventoryTest {
    @TempDir Path directory;
    private MockedStatic<Bukkit> server;
    @BeforeEach void serverThread() {
        server = mockStatic(Bukkit.class);
        server.when(Bukkit::isPrimaryThread).thenReturn(true);
    }
    @AfterEach void closeServer() { server.close(); }

    private record Context(Player player, PlayerInventory inventory, BalanceRepository balances, TradeService service) {}
    private Context context(SqliteStore store, ItemStack... items) throws Exception {
        var inventory = inventory(items);
        var player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        when(player.getInventory()).thenReturn(inventory);
        var balances = new BalanceRepository(store);
        balances.set(player.getUniqueId(), 100);
        return new Context(player, inventory, balances, new TradeService(balances));
    }
    private TradeTerms terms(long currency, int stones) {
        return new TradeTerms(currency, stones == 0 ? List.of() : List.of(new ItemAmount("minecraft:stone", stones)));
    }

    @Test void consumesAcrossStacksAndGivesRewardUsingCommonDelivery() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 2, null), stack(Material.STONE, 3, null), stack(Material.GOLD_INGOT, 1, null));
            assertEquals(TradeService.Result.SUCCESS, c.service.execute(c.player, terms(20, 4), 5, List.of(stack(Material.DIAMOND, 1, null))));
            assertEquals(85, c.balances.get(c.player.getUniqueId()));
            assertEquals("minecraft:diamond", c.inventory.getStorageContents()[0].getType().getKey().toString());
            assertEquals(1, c.inventory.getStorageContents()[1].getAmount());
            assertEquals("minecraft:gold_ingot", c.inventory.getStorageContents()[2].getType().getKey().toString());
            verify(c.inventory, never()).getArmorContents();
            verify(c.inventory, never()).getItemInOffHand();
        }
    }

    @Test void questLimitIsSharedAcrossNpcsAndLeavesNormalTradesUnlimited() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var first = new TradeRequest(c.player, UUID.randomUUID(), 1, 11);
            var otherNpc = new TradeRequest(c.player, UUID.randomUUID(), 2, 11);
            assertEquals(TradeService.Result.INSUFFICIENT_BALANCE,
                    c.service.executeQuest(first, 1, terms(101, 1), 0, List.of()));
            assertEquals(0, c.balances.questCount(c.player.getUniqueId(), 11));

            assertEquals(TradeService.Result.SUCCESS,
                    c.service.executeQuest(first, 1, terms(20, 1), 5, List.of()));
            assertEquals(TradeService.Result.QUEST_LIMIT_REACHED,
                    c.service.executeQuest(otherNpc, 1, terms(20, 1), 5, List.of()));
            assertEquals(1, c.balances.questCount(c.player.getUniqueId(), 11));
            assertEquals(85, c.balances.get(c.player.getUniqueId()));
            assertEquals(3, c.inventory.getStorageContents()[0].getAmount());

            assertEquals(TradeService.Result.SUCCESS, c.service.execute(c.player, terms(20, 1), 5, List.of()));
            assertEquals(TradeService.Result.SUCCESS, c.service.execute(c.player, terms(20, 1), 5, List.of()));
            assertEquals(55, c.balances.get(c.player.getUniqueId()));
            assertEquals(1, c.balances.questCount(c.player.getUniqueId(), 11));
        }
    }

    @Test void questLosingALateRaceRestoresPaymentItems() throws Exception {
        try (var store = SqliteStore.open(directory); var other = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            UUID playerId = c.player.getUniqueId();
            var competing = new BalanceRepository(other);
            var racing = spy(c.balances);
            doAnswer(call -> {
                assertEquals(BalanceRepository.QuestSettlement.SETTLED, competing.settleQuest(playerId, 11, 1, 0, 10));
                return call.callRealMethod();
            }).when(racing).settleQuest(playerId, 11, 1, 20, 5);

            var request = new TradeRequest(c.player, UUID.randomUUID(), 1, 11);
            assertEquals(TradeService.Result.QUEST_LIMIT_REACHED,
                    new TradeService(racing).executeQuest(request, 1, terms(20, 2), 5,
                            List.of(stack(Material.DIAMOND, 1, null))));
            assertEquals(1, c.balances.questCount(playerId, 11));
            assertEquals(110, c.balances.get(playerId));
            assertEquals(4, c.inventory.getStorageContents()[0].getAmount());
            verify(c.inventory, never()).addItem(any(ItemStack.class));
        }
    }

    @Test void failedValidationConsumesNothing() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            assertEquals(TradeService.Result.INSUFFICIENT_BALANCE, c.service.execute(c.player, terms(101, 4), 0, List.of()));
            assertEquals(TradeService.Result.INSUFFICIENT_ITEMS, c.service.execute(c.player, terms(0, 5), 0, List.of()));
            assertEquals(100, c.balances.get(c.player.getUniqueId()));
            assertEquals(4, c.inventory.getStorageContents()[0].getAmount());
            verify(c.inventory, never()).setStorageContents(any(ItemStack[].class));
        }
    }

    @Test void failedSaveRestoresPaymentItemsAndGivesNoRewards() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null), stack(Material.GOLD_INGOT, 1, null));
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("CREATE TRIGGER reject_trade BEFORE UPDATE ON balances BEGIN SELECT RAISE(ABORT, 'test failure'); END");
                }
                return null;
            });
            assertThrows(SQLException.class, () -> c.service.execute(c.player, terms(20, 4), 5, List.of(stack(Material.DIAMOND, 1, null))));
            assertEquals(100, c.balances.get(c.player.getUniqueId()));
            assertEquals(4, c.inventory.getStorageContents()[0].getAmount());
            assertEquals("minecraft:gold_ingot", c.inventory.getStorageContents()[1].getType().getKey().toString());
            verify(c.inventory, never()).addItem(any(ItemStack.class));
        }
    }

    @Test void balanceRaceAndOverflowRestoreItems() throws Exception {
        try (var store = SqliteStore.open(directory); var other = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var racing = spy(c.balances);
            var external = new BalanceRepository(other);
            UUID playerId = c.player.getUniqueId();
            doAnswer(call -> {
                assertTrue(external.withdraw(c.player.getUniqueId(), 100));
                return call.callRealMethod();
            }).when(racing).settle(playerId, 20, 0);
            assertEquals(TradeService.Result.BALANCE_REJECTED, new TradeService(racing).execute(c.player, terms(20, 4), 0, List.of()));
            assertEquals(0, c.balances.get(c.player.getUniqueId()));
            assertEquals(4, c.inventory.getStorageContents()[0].getAmount());
            c.balances.set(c.player.getUniqueId(), Long.MAX_VALUE);
            assertEquals(TradeService.Result.BALANCE_REJECTED, c.service.execute(c.player, terms(0, 4), 1, List.of()));
            assertEquals(4, c.inventory.getStorageContents()[0].getAmount());
        }
    }

    @Test void overflowRewardIsDroppedAtThePlayerLocation() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var world = mock(World.class);
            var location = new Location(world, 1, 2, 3);
            when(c.player.getWorld()).thenReturn(world);
            when(c.player.getLocation()).thenReturn(location);
            assertEquals(TradeService.Result.SUCCESS, c.service.execute(c.player, terms(20, 1), 0, List.of(stack(Material.DIAMOND, 2, null))));
            var dropped = org.mockito.ArgumentCaptor.forClass(ItemStack.class);
            verify(world).dropItemNaturally(eq(location), dropped.capture());
            assertEquals(2, dropped.getValue().getAmount());
            assertEquals(80, c.balances.get(c.player.getUniqueId()));
        }
    }

    @Test void deliveryFailureIsDistinctFromUncommittedPaymentAndIsNotRefundedBlindly() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var world = mock(World.class);
            var location = new Location(world, 1, 2, 3);
            when(c.player.getWorld()).thenReturn(world);
            when(c.player.getLocation()).thenReturn(location);
            when(world.dropItemNaturally(eq(location), any(ItemStack.class))).thenThrow(new IllegalStateException("delivery failure"));
            assertThrows(TradeService.DeliveryException.class, () -> c.service.execute(c.player, terms(20, 1), 0, List.of(stack(Material.DIAMOND, 1, null))));
            assertEquals(80, c.balances.get(c.player.getUniqueId()));
            assertEquals(3, c.inventory.getStorageContents()[0].getAmount());
        }
    }

    @Test void rejectsInvalidRewardsAndOffThreadUseBeforeChangingState() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            assertThrows(IllegalArgumentException.class, () -> c.service.execute(c.player, terms(20, 1), -1, List.of()));
            assertThrows(IllegalArgumentException.class, () -> c.service.execute(c.player, terms(20, 1), 0, List.of(stack(Material.DIAMOND, 0, null))));
            server.when(Bukkit::isPrimaryThread).thenReturn(false);
            assertThrows(IllegalStateException.class, () -> c.service.execute(c.player, terms(20, 1), 0, List.of()));
            assertEquals(100, c.balances.get(c.player.getUniqueId()));
            assertEquals(4, c.inventory.getStorageContents()[0].getAmount());
            verify(c.inventory, never()).setStorageContents(any(ItemStack[].class));
        }
    }

    @Test void uncertainCommitDoesNotRestorePaymentOrAttemptRewards() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var uncertain = spy(c.balances);
            UUID playerId = c.player.getUniqueId();
            doAnswer(call -> {
                boolean settled = (Boolean) call.callRealMethod();
                assertTrue(settled);
                throw new BalanceRepository.SettlementUncertainException(new SQLException("commit status unknown"));
            }).when(uncertain).settle(playerId, 20, 0);
            assertThrows(BalanceRepository.SettlementUncertainException.class,
                    () -> new TradeService(uncertain).execute(c.player, terms(20, 1), 0, List.of(stack(Material.DIAMOND, 1, null))));
            assertEquals(80, c.balances.get(playerId));
            assertEquals(3, c.inventory.getStorageContents()[0].getAmount());
            verify(c.inventory, never()).addItem(any(ItemStack.class));
        }
    }

    @Test void staleInventoryDoesNotChargeAndDoesNotOverwriteUnrelatedItems() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var changing = spy(c.balances);
            UUID playerId = c.player.getUniqueId();
            doAnswer(call -> {
                c.inventory.setStorageContents(new ItemStack[]{stack(Material.DIAMOND, 1, null)});
                return call.callRealMethod();
            }).when(changing).get(playerId);
            assertEquals(TradeService.Result.INVENTORY_CHANGED, new TradeService(changing).execute(c.player, terms(20, 1), 0, List.of()));
            assertEquals(100, c.balances.get(playerId));
            assertEquals("minecraft:diamond", c.inventory.getStorageContents()[0].getType().getKey().toString());
        }
    }

    @Test void inventoryApiFailureBeforePaymentDoesNotCharge() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var c = context(store, stack(Material.STONE, 4, null));
            var failure = new IllegalStateException("inventory write failed");
            doThrow(failure).doNothing().when(c.inventory).setStorageContents(any(ItemStack[].class));
            assertSame(failure, assertThrows(IllegalStateException.class, () -> c.service.execute(c.player, terms(20, 1), 0, List.of())));
            assertEquals(100, c.balances.get(c.player.getUniqueId()));
            verify(c.inventory, times(2)).setStorageContents(any(ItemStack[].class));
        }
    }
}
