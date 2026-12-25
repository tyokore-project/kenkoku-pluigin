package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NpcDefinitionRepositoryTest {
    @TempDir Path directory;

    private final TradeFileDefinition quest = new TradeFileDefinition("Quest", Type.QUEST,
            new TradeTerms(10, List.of(new ItemAmount("minecraft:stone", 2), new ItemAmount("minecraft:stone", 1))),
            3, List.of(new ItemAmount("minecraft:emerald", 1)), null);

    @Test void sharesOneTradeBetweenNpcsAndRoundTripsDefinitions() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var owner = new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 2, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", "Quest", quest),
                            new Offer(7, 1, "minecraft:stick", "表示のみ", null)));
            repository.saveTrade(7, quest);
            repository.save(owner);
            var sharer = new NpcFileDefinition(2, "Sharer", NpcFileDefinition.Type.TRADE, "skin", 1, "farmer",
                    List.of(new Offer(5, 3, "minecraft:paper", null)));
            repository.save(sharer);

            assertEquals(quest, repository.trade(5).orElseThrow());
            assertEquals(owner, repository.npc(1).orElseThrow());
            var display = repository.npcForDisplay(1).orElseThrow().offers();
            assertEquals(List.of(quest, quest), display.stream().map(Offer::definition).toList());
            assertEquals("表示のみ", display.get(1).viewName());
            assertEquals(quest, repository.npcForDisplay(2).orElseThrow().offers().getFirst().definition());
            assertEquals(sharer, repository.npc(2).orElseThrow());
            assertTrue(repository.npc(3).isEmpty());
            assertTrue(repository.trade(6).isEmpty());
        }
    }

    @Test void referencesDoNotReadTradeItemsUntilResolved() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            repository.saveTrade(5, quest);
            var npc = new NpcFileDefinition(2, "Sharer", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 3, "minecraft:paper", null)));
            repository.save(npc);
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.execute("ALTER TABLE trade_cost_items RENAME TO hidden_costs");
                    statement.execute("ALTER TABLE trade_reward_items RENAME TO hidden_rewards");
                }
                return null;
            });
            assertEquals(npc, repository.npc(2).orElseThrow());
        }
    }

    @Test void keepsQuestCountsIndependentOfDefinitions() throws Exception {
        var player = java.util.UUID.randomUUID();
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var balances = new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(store);
            repository.save(new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", quest))));
            balances.settleQuest(player, 5, 1, 0, 10);
        }
        try (var store = JdbcStore.open(directory)) {
            assertEquals(1, new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(store)
                    .questCount(player, 5));
        }
    }

    @Test void rejectsUnresolvedIdsAndUnknownReferences() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            assertThrows(IllegalArgumentException.class, () -> repository.save(new NpcFileDefinition(null, "NoId",
                    NpcFileDefinition.Type.TRADE, null, 1, null, List.of())));
            assertThrows(IllegalArgumentException.class, () -> repository.save(new NpcFileDefinition(1, "NoTrade",
                    NpcFileDefinition.Type.TRADE, null, 1, null, List.of(new Offer(null, 0, "minecraft:emerald", quest)))));
            assertThrows(SQLException.class, () -> repository.save(new NpcFileDefinition(1, "Missing",
                    NpcFileDefinition.Type.TRADE, null, 1, null, List.of(new Offer(9, 0, "minecraft:emerald", null)))));
        }
    }

    @Test void rollsBackEverythingWhenOneOfferFails() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var npc = new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", quest), new Offer(7, 1, "minecraft:paper", null)));
            assertThrows(SQLException.class, () -> repository.save(npc));
            assertTrue(repository.npc(1).isEmpty());
            assertTrue(repository.trade(5).isEmpty());
        }
    }

    @Test void addsViewNameColumnToAnExistingDatabaseAsNull() throws Exception {
        Path dir = Files.createDirectories(directory.resolve("old"));
        try (var store = JdbcStore.open(dir)) {
            store.execute(connection -> {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("CREATE TABLE npcs (id INTEGER PRIMARY KEY, name VARCHAR(255) NOT NULL UNIQUE,"
                            + " type TEXT NOT NULL, skin TEXT, level INTEGER NOT NULL, profession TEXT)");
                    statement.executeUpdate("CREATE TABLE trades (id INTEGER PRIMARY KEY, title TEXT NOT NULL,"
                            + " type TEXT NOT NULL, currency_cost BIGINT NOT NULL, currency_reward BIGINT NOT NULL,"
                            + " completion_limit INTEGER)");
                    statement.executeUpdate("CREATE TABLE npc_offers (npc_id INTEGER NOT NULL REFERENCES npcs(id),"
                            + " slot INTEGER NOT NULL, trade_id INTEGER NOT NULL REFERENCES trades(id),"
                            + " view_item_id TEXT NOT NULL, inline INTEGER NOT NULL, PRIMARY KEY (npc_id, slot))");
                    statement.executeUpdate("INSERT INTO npcs VALUES (1, 'Old', 'TRADE', NULL, 1, NULL)");
                    statement.executeUpdate("INSERT INTO trades VALUES (5, 'Quest', 'QUEST', 10, 3, NULL)");
                    statement.executeUpdate("INSERT INTO npc_offers VALUES (1, 0, 5, 'minecraft:emerald', 0)");
                }
                return null;
            });
            var repository = new NpcDefinitionRepository(store);
            var stored = repository.npc(1).orElseThrow();
            assertNull(stored.offers().getFirst().viewName());
            var replaced = new NpcFileDefinition(1, "Old", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", "Quest", null)));
            repository.replace(replaced);
            assertEquals(replaced, repository.npc(1).orElseThrow());
        }
        // Reopening an already-migrated database is a no-op.
        try (var store = JdbcStore.open(dir)) {
            assertEquals("Quest", new NpcDefinitionRepository(store).npc(1).orElseThrow()
                    .offers().getFirst().viewName());
        }
    }
}
