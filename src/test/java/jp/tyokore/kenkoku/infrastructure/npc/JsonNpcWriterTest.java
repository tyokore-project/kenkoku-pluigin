package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition.Type;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class JsonNpcWriterTest {
    @TempDir Path directory;

    @Test void writesAndReadsBackMultipleTradesAndRewards() throws Exception {
        var definition = new NpcFileDefinition(8, "商人", NpcFileDefinition.Type.TRADE, null, 1, null, List.of(
                new Offer(12, 1, "minecraft:emerald", "収集", new TradeFileDefinition("収集", Type.QUEST,
                        new TradeTerms(5, List.of(new ItemAmount("minecraft:stone", 2))), 15,
                        List.of(new ItemAmount("minecraft:emerald", 1)), 2)),
                new Offer(13, 2, "minecraft:paper", new TradeFileDefinition("販売", Type.SELL,
                        new TradeTerms(0, List.of()), 0, List.of(new ItemAmount("minecraft:paper", 3)), null)),
                new Offer(14, 3, "minecraft:paper", "表示のみ", null), new Offer(15, 4, "minecraft:stick", null)));
        var file = Files.writeString(directory.resolve("npc.json"), new JsonNpcWriter().write(definition));
        assertEquals(definition, new NpcDefinitionReader().read(file, NpcDefinitionReader.Format.JSON));
    }
}
