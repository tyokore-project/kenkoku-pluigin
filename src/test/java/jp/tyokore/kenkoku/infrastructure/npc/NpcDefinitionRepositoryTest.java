package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NpcDefinitionRepositoryTest {
    @TempDir Path directory;

    private final TradeFileDefinition quest = new TradeFileDefinition("Quest", Type.QUEST,
            new TradeTerms(10, List.of(new ItemAmount("minecraft:stone", 2), new ItemAmount("minecraft:stone", 1))),
            3, List.of(new ItemAmount("minecraft:emerald", 1)), null);

    @Test void sharesOneTradeBetweenNpcsAndRoundTripsDefinitions() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var owner = new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 2, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", quest)));
            repository.save(owner);
            var sharer = new NpcFileDefinition(2, "Sharer", NpcFileDefinition.Type.TRADE, "skin", 1, "farmer",
                    List.of(new Offer(5, 3, "minecraft:paper", null)));
            repository.save(sharer);

            assertEquals(quest, repository.trade(5).orElseThrow());
            assertEquals(owner, repository.npc(1).orElseThrow());
            assertEquals(sharer, repository.npc(2).orElseThrow());
            assertTrue(repository.npc(3).isEmpty());
            assertTrue(repository.trade(6).isEmpty());
        }
    }

    @Test void keepsQuestCountsIndependentOfDefinitions() throws Exception {
        var player = java.util.UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var balances = new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(store);
            repository.save(new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", quest))));
            balances.settleQuest(player, 5, 1, 0, 10);
        }
        try (var store = SqliteStore.open(directory)) {
            assertEquals(1, new jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository(store)
                    .questCount(player, 5));
        }
    }

    @Test void rejectsUnresolvedIdsAndUnknownReferences() throws Exception {
        try (var store = SqliteStore.open(directory)) {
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
        try (var store = SqliteStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var npc = new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", quest), new Offer(7, 1, "minecraft:paper", null)));
            assertThrows(SQLException.class, () -> repository.save(npc));
            assertTrue(repository.npc(1).isEmpty());
            assertTrue(repository.trade(5).isEmpty());
        }
    }
}
