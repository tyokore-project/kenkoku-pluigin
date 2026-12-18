package jp.tyokore.kenkoku.application.currency;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.currency.WalletService.WithdrawResult;
import jp.tyokore.kenkoku.application.npc.DefinitionReferenceValidator;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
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

class WalletTradeIntegrationTest {
    @TempDir Path directory;

    private MockedStatic<Bukkit> bukkit;

    @BeforeEach void onServerThread() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
    }

    @AfterEach void close() {
        bukkit.close();
    }

    @Test void earnsCurrencyWithoutAWalletBuysOneThenWithdrawsABanknote() throws Exception {
        var player = mock(Player.class);
        var playerId = UUID.randomUUID();
        when(player.getUniqueId()).thenReturn(playerId);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
        when(player.getInventory()).thenReturn(inventory);

        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var definitions = new NpcDefinitionRepository(store);
            var reload = new NpcReloadService(definitions, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(definitions));
            Path npcs = directory.resolve("npcs");
            java.nio.file.Files.createDirectories(npcs);
            java.nio.file.Files.copy(Path.of("src/test/resources/wallet-npc.conf"), npcs.resolve("wallet-npc.conf"));
            assertEquals(List.of(1), reload.reload(npcs, "hocon").applied());

            var npc = definitions.npc(1).orElseThrow();
            var trades = new TradeService(balances);

            var quest = npc.offers().get(0);
            assertEquals(TradeService.Result.SUCCESS,
                    trades.executeQuest(new TradeRequest(player, UUID.randomUUID(), 1, quest.tradeId()),
                            quest.definition().limit(), quest.definition().costs(),
                            quest.definition().currencyReward(), List.of()));
            assertEquals(100, balances.get(playerId));

            ItemStack wallet = stack();
            var sale = npc.offers().get(1);
            assertEquals("wallet", sale.definition().itemRewards().getFirst().key());
            assertEquals(TradeService.Result.SUCCESS,
                    trades.execute(player, sale.definition().costs(), 0, List.of(wallet)));
            assertEquals(50, balances.get(playerId));
            verify(inventory).addItem(wallet);

            BanknoteFactory notes = mock(BanknoteFactory.class);
            ItemStack note = stack();
            when(notes.create(40)).thenReturn(note);
            assertEquals(WithdrawResult.WITHDRAWN,
                    new WalletService(balances, notes,
                            new jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery(store),
                            mock(java.util.logging.Logger.class)).withdraw(player, 40));
            assertEquals(10, balances.get(playerId));
            verify(inventory).addItem(note);
        }
    }

    // The material is a mock enum because Material.isAir() needs the server registry, absent in unit tests.
    private static ItemStack stack() {
        ItemStack item = mock(ItemStack.class);
        when(item.clone()).thenReturn(item);
        when(item.getType()).thenReturn(mock(Material.class));
        when(item.getAmount()).thenReturn(1);
        return item;
    }
}
