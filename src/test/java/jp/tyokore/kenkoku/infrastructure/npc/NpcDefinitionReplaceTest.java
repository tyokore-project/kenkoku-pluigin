package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.storage.SqliteStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NpcDefinitionReplaceTest {
    @TempDir Path directory;

    private final TradeFileDefinition first = new TradeFileDefinition("First", Type.QUEST,
            new TradeTerms(0, List.of()), 0, List.of(), null);
    private final TradeFileDefinition second = new TradeFileDefinition("Second", Type.SELL,
            new TradeTerms(4, List.of(new ItemAmount("minecraft:stone", 1))), 2, List.of(), null);
    private final TradeFileDefinition third = new TradeFileDefinition("Third", Type.BUY,
            new TradeTerms(1, List.of()), 1, List.of(new ItemAmount("minecraft:paper", 2)), null);

    @Test void replacesOnlyTheTargetNpcAndKeepsCountsAndBalances() throws Exception {
        var player = UUID.randomUUID();
        try (var store = SqliteStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var balances = new BalanceRepository(store);
            repository.save(new NpcFileDefinition(1, "First", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", first))));
            repository.save(new NpcFileDefinition(2, "Second", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(6, 0, "minecraft:diamond", second))));
            balances.deposit(player, 50);
            balances.settleQuest(player, 6, 1, 0, 0);

            var replaced = new NpcFileDefinition(1, "Renamed", NpcFileDefinition.Type.TRADE, "skin", 2, "farmer",
                    List.of(new Offer(7, 0, "minecraft:paper", third), new Offer(6, 1, "minecraft:diamond", null)));
            repository.replace(replaced);

            assertEquals(replaced, repository.npc(1).orElseThrow());
            assertEquals(second, repository.trade(6).orElseThrow());
            assertTrue(repository.trade(5).isPresent());
            assertEquals(50, balances.get(player));
            assertEquals(1, balances.questCount(player, 6));
        }
    }

    @Test void rollsBackTheWholeReplacementOnFailure() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var original = new NpcFileDefinition(1, "First", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", first)));
            repository.save(original);

            var broken = new NpcFileDefinition(1, "Broken", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(9, 0, "minecraft:paper", third), new Offer(8, 1, "minecraft:stick", null)));
            assertThrows(SQLException.class, () -> repository.replace(broken));

            assertEquals(original, repository.npc(1).orElseThrow());
            assertTrue(repository.trade(9).isEmpty());
        }
    }

    @Test void replaceInsertsAnAbsentNpc() throws Exception {
        try (var store = SqliteStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var npc = new NpcFileDefinition(3, "New", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(4, 0, "minecraft:emerald", first)));
            repository.replace(npc);
            assertEquals(npc, repository.npc(3).orElseThrow());
        }
    }
}
