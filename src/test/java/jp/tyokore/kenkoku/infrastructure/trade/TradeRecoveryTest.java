package jp.tyokore.kenkoku.infrastructure.trade;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TradeRecoveryTest {
    @TempDir Path directory;

    private MockedStatic<Bukkit> bukkit;
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final UUID playerId = UUID.randomUUID();
    private final TradeRequest request = new TradeRequest(player, UUID.randomUUID(), 1, 7);
    private final TradeTerms terms = new TradeTerms(10, List.of());

    @BeforeEach void onServerThread() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
        when(player.getUniqueId()).thenReturn(playerId);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
    }

    @AfterEach void close() {
        bukkit.close();
    }

    @Test void anUncertainDeliveryBlocksTheRetryAndKeepsOneSettlement() throws Exception {
        when(inventory.addItem(any())).thenThrow(new IllegalStateException("inventory failed"));
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.set(playerId, 100);
            var trades = new TradeService(balances);
            var recovery = new TradeRecovery(store);

            assertThrows(TradeService.DeliveryException.class,
                    () -> trades.executeQuest(request, 2, terms, 0, List.of(reward())));
            assertEquals(90, balances.get(playerId));
            assertEquals(1, balances.questCount(playerId, 7));

            recovery.markPending(playerId, request.tradeId(), "delivery unknown");
            recovery.markPending(playerId, request.tradeId(), "delivery unknown");
            assertEquals(1, recovery.pending().size());
            assertEquals(List.of(request.tradeId()), recovery.pendingIds(playerId));
            assertTrue(recovery.pendingIds(UUID.randomUUID()).isEmpty());

            if (!recovery.isPending(playerId, request.tradeId())) {
                trades.executeQuest(request, 2, terms, 0, List.of(reward()));
            }
            assertEquals(1, balances.questCount(playerId, 7));
            assertEquals(90, balances.get(playerId));
        }
        try (var store = JdbcStore.open(directory)) {
            var recovery = new TradeRecovery(store);
            assertTrue(recovery.isPending(playerId, request.tradeId()), () -> "pending state must survive a restart");
            recovery.resolve(playerId, request.tradeId());
            assertTrue(recovery.pending().isEmpty());
        }
    }

    @Test void aRolledBackSettlementLeavesNothingCommittedOrPending() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            balances.set(playerId, 100);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate(
                            "CREATE TRIGGER fail_counts BEFORE INSERT ON quest_counts BEGIN SELECT RAISE(ABORT, 'boom'); END;");
                }
                return null;
            });

            assertThrows(SQLException.class, () -> balances.settleQuest(playerId, 7, 1, 10, 0));
            assertEquals(100, balances.get(playerId));
            assertEquals(0, balances.questCount(playerId, 7));
            assertTrue(new TradeRecovery(store).pending().isEmpty());
        }
    }

    private static ItemStack reward() {
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.getType()).thenReturn(mock(Material.class));
        when(item.getAmount()).thenReturn(1);
        return item;
    }
}
