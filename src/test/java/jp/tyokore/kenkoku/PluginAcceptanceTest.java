package jp.tyokore.kenkoku;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.country.CountryQuery;
import jp.tyokore.kenkoku.application.npc.DefinitionReferenceValidator;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.application.currency.WalletService;
import jp.tyokore.kenkoku.application.point.NearbyPointQuery;
import jp.tyokore.kenkoku.application.trade.TradeRequest;
import jp.tyokore.kenkoku.application.trade.TradeService;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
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
import static org.mockito.Mockito.*;

/** First-release acceptance over the real database with Paper boundaries mocked. */
class PluginAcceptanceTest {
    @TempDir Path directory;

    private MockedStatic<Bukkit> bukkit;
    private final Player player = mock(Player.class);
    private final UUID playerId = UUID.randomUUID();

    @BeforeEach void onServerThread() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::isPrimaryThread).thenReturn(true);
        when(player.getUniqueId()).thenReturn(playerId);
        PlayerInventory inventory = mock(PlayerInventory.class);
        when(inventory.getStorageContents()).thenReturn(new ItemStack[36]);
        when(player.getInventory()).thenReturn(inventory);
    }

    @AfterEach void close() {
        bukkit.close();
    }

    @Test void firstReleaseFlowWorksEndToEnd() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var balances = new BalanceRepository(store);
            var definitions = new NpcDefinitionRepository(store);

            Path npcs = Files.createDirectories(directory.resolve("npcs"));
            Files.writeString(npcs.resolve("merchant.conf"), """
                    id = 1
                    name = "商人"
                    trades = [
                      { id = 10, slot = 0, view_item_id = "minecraft:emerald", title = "お手伝い", type = quest,
                        costs = { currency = 0 }, rewards = { currency = 100 } }
                    ]
                    """);
            var reload = new NpcReloadService(definitions, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(definitions));
            assertEquals(List.of(1), reload.reload(npcs, "hocon").applied());

            var trades = new TradeService(balances);
            var offer = definitions.npc(1).orElseThrow().offers().getFirst();
            assertEquals(TradeService.Result.SUCCESS, trades.executeQuest(
                    new TradeRequest(player, UUID.randomUUID(), 1, offer.tradeId()),
                    offer.definition().limit(), offer.definition().costs(),
                    offer.definition().currencyReward(), List.of()));
            assertEquals(100, balances.get(playerId));

            BanknoteFactory notes = mock(BanknoteFactory.class);
            ItemStack note = stack();
            when(notes.create(40)).thenReturn(note);
            assertEquals(WalletService.WithdrawResult.WITHDRAWN,
                    new WalletService(balances, notes,
                            new jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery(store),
                            mock(java.util.logging.Logger.class)).withdraw(player, 40));
            assertEquals(60, balances.get(playerId));

            var countries = new CountryRepository(store);
            countries.save(new Country(1, "建国", List.of(playerId)));
            var nationalities = new NationalityRepository(store);
            nationalities.assign(playerId, 1);
            assertEquals("建国",
                    new CountryQuery(countries, nationalities).countryOf(playerId).orElseThrow().name());

            var points = new TeleportPointRepository(store);
            points.save(1, new TeleportPoint("spawn", "world", "minecraft:overworld", 3, 64, 4, 0, 0, 1));
            assertEquals(1,
                    new NearbyPointQuery(points).nearby("world", "minecraft:overworld", 0, 64, 0, 10).size());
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
