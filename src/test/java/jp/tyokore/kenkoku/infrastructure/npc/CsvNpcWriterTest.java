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

class CsvNpcWriterTest {
    @TempDir Path directory;

    private final CsvNpcWriter writer = new CsvNpcWriter();
    private final CsvNpcReader reader = new CsvNpcReader();

    @Test void writesAndReadsBackCostsRewardsAndReferences() throws Exception {
        var definition = new NpcFileDefinition(8, "商人", NpcFileDefinition.Type.TRADE, "skin", 2, "farmer", List.of(
                new Offer(12, 0, "minecraft:emerald", "収集", new TradeFileDefinition("収集", Type.QUEST,
                        new TradeTerms(7, List.of(new ItemAmount("minecraft:stone", 2))), 3,
                        List.of(new ItemAmount("minecraft:emerald", 1)), null)),
                new Offer(13, 1, "minecraft:paper", "別名表示", null), new Offer(14, 2, "minecraft:stick", null)));
        var file = Files.writeString(directory.resolve("npc.csv"), writer.write(definition));
        assertEquals(definition, reader.read(file));
    }

    @Test void escapesSeparatorsAndQuotes() throws Exception {
        var definition = new NpcFileDefinition(1, "a,b \"quoted\"", NpcFileDefinition.Type.TRADE, null, 1, null,
                List.of(new Offer(5, 0, "minecraft:emerald", new TradeFileDefinition("改行\nあり", Type.SELL,
                        new TradeTerms(0, List.of()), 0, List.of(), null))));
        var file = Files.writeString(directory.resolve("escaped.csv"), writer.write(definition));
        assertEquals(definition, reader.read(file));
    }

    @Test void writesTeleportNpcs() throws Exception {
        var definition = new NpcFileDefinition(3, "案内", NpcFileDefinition.Type.TELEPORT, null, 1, null, List.of());
        var file = Files.writeString(directory.resolve("guide.csv"), writer.write(definition));
        assertEquals(definition, reader.read(file));
    }
}
