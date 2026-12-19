package jp.tyokore.kenkoku.application.npc;

import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class DefinitionReferenceValidatorTest {
    @TempDir Path directory;

    private final TradeFileDefinition quest = new TradeFileDefinition("Quest", Type.QUEST,
            new TradeTerms(10, List.of(new ItemAmount("minecraft:stone", 2))), 3, List.of(), null);
    private final TradeFileDefinition other = new TradeFileDefinition("Other", Type.SELL,
            new TradeTerms(1, List.of()), 1, List.of(), null);

    @Test void reportsOnlyMissingOrConflictingReferences() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var validator = new DefinitionReferenceValidator(repository);
            repository.save(new NpcFileDefinition(1, "Owner", NpcFileDefinition.Type.TRADE, null, 1, null,
                    List.of(new Offer(5, 0, "minecraft:emerald", quest))));

            assertEquals(List.of(), validator.validate(npc(new Offer(5, 0, "minecraft:paper", null))));
            assertEquals(List.of(), validator.validate(npc(new Offer(5, 0, "minecraft:paper", quest))));
            assertEquals(1, validator.validate(npc(new Offer(5, 0, "minecraft:paper", other))).size());
            assertEquals(1, validator.validate(npc(new Offer(8, 0, "minecraft:paper", null))).size());
            // view_name is display-only and does not affect validation.
            assertEquals(List.of(), validator.validate(npc(new Offer(5, 0, "minecraft:paper", "別名", null))));
            assertEquals(List.of(), validator.validate(npc(new Offer(5, 0, "minecraft:paper", "Quest", quest))));
            assertEquals(1, validator.validate(npc(new Offer(5, 0, "minecraft:paper", "Quest", other))).size());
        }
    }

    private static NpcFileDefinition npc(Offer offer) {
        return new NpcFileDefinition(2, "Reader", NpcFileDefinition.Type.TRADE, null, 1, null, List.of(offer));
    }
}
