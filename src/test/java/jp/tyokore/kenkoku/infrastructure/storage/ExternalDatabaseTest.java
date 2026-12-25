package jp.tyokore.kenkoku.infrastructure.storage;

import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.role.RoleRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Runs the storage operations against a real external database when one is
 * configured. Set KENKOKU_TEST_DB_URL (database name must end with _test),
 * KENKOKU_TEST_DB_DRIVER (MYSQL or POSTGRESQL), KENKOKU_TEST_DB_USER and
 * KENKOKU_TEST_DB_PASSWORD.
 */
class ExternalDatabaseTest {
    @Test void balancesAndDefinitionsWorkOnTheConfiguredDatabase() throws Exception {
        String url = System.getenv("KENKOKU_TEST_DB_URL");
        boolean valid = url != null && url.split("\\?")[0].endsWith("_test");
        if (!valid && Boolean.parseBoolean(System.getenv("KENKOKU_TEST_DB_REQUIRED"))) {
            fail("External test database is required; set KENKOKU_TEST_DB_URL ending with _test");
        }
        assumeTrue(valid, "External test database is not configured");
        var driver = DatabaseSettings.Driver.valueOf(System.getenv().getOrDefault("KENKOKU_TEST_DB_DRIVER", "MYSQL"));
        var settings = new DatabaseSettings(driver, url, System.getenv("KENKOKU_TEST_DB_USER"),
                System.getenv("KENKOKU_TEST_DB_PASSWORD"));
        try (var store = JdbcStore.open(settings)) {
            var balances = new BalanceRepository(store);
            var definitions = new NpcDefinitionRepository(store);
            var player = UUID.randomUUID();
            var countries = new CountryRepository(store);
            var members = new NationalityRepository(store);
            var roles = new RoleRepository(store);
            int countryId = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
            assertTrue(countries.findAny(countryId).isEmpty());
            countries.save(new CountryRepository.Country(countryId, "New Town " + player, List.of()));
            countries.addKing(countryId, player, true);
            assertEquals(List.of("king"), roles.rolesOf(player));
            countries.removeKing(countryId, player);
            assertTrue(roles.rolesOf(player).isEmpty());
            assertEquals(countryId, members.countryOf(player).orElseThrow());

            assertTrue(balances.deposit(player, 100));
            assertTrue(balances.withdraw(player, 40));
            assertFalse(balances.withdraw(player, 61));
            assertEquals(60, balances.get(player));
            assertEquals(BalanceRepository.QuestSettlement.SETTLED, balances.settleQuest(player, 7, 2, 10, 5));
            assertEquals(1, balances.questCount(player, 7));

            var trade = new TradeFileDefinition("External", Type.QUEST,
                    new TradeTerms(3, List.of(new ItemAmount("minecraft:stone", 2))), 1,
                    List.of(new ItemAmount("minecraft:paper", 1)), null);
            var npc = new NpcFileDefinition(9001, "External-" + player, NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(9101, 0, "minecraft:emerald", trade)));
            definitions.replace(npc);
            assertEquals(npc, definitions.npc(9001).orElseThrow());
            assertEquals(trade, definitions.trade(9101).orElseThrow());
        }
    }
}
