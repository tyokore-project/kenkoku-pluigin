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

class HoconNpcWriterTest {
    @TempDir Path directory;

    private final HoconNpcWriter writer = new HoconNpcWriter();
    private final NpcDefinitionReader reader = new NpcDefinitionReader();

    @Test void writesAndReadsBackTheSameDefinition() throws Exception {
        var definition = new NpcFileDefinition(8, "商人", NpcFileDefinition.Type.TRADE, "skin", 2, "farmer", List.of(
                new Offer(12, 1, "minecraft:emerald", "収集", new TradeFileDefinition("収集", Type.QUEST,
                        new TradeTerms(9007199254740993L,
                                List.of(new ItemAmount("minecraft:stone", 2), new ItemAmount("minecraft:stone", 1))),
                        15, List.of(new ItemAmount("minecraft:emerald", 1)), null)),
                new Offer(13, 2, "minecraft:paper", "別名表示", null), new Offer(14, 3, "minecraft:stick", null)));
        var file = Files.writeString(directory.resolve("npc.conf"), writer.write(definition));
        assertEquals(definition, reader.read(file, NpcDefinitionReader.Format.HOCON));
    }

    @Test void writesTeleportNpcsWithoutOffers() throws Exception {
        var definition = new NpcFileDefinition(3, "案内", NpcFileDefinition.Type.TELEPORT, null, 1, null, List.of());
        var file = Files.writeString(directory.resolve("guide.conf"), writer.write(definition));
        assertEquals(definition, reader.read(file, NpcDefinitionReader.Format.HOCON));
    }

    @Test void writesALimitedQuestThatKeepsItsLimit() throws Exception {
        var definition = new NpcFileDefinition(1, "Limits", NpcFileDefinition.Type.TRADE, null, 1, null, List.of(
                new Offer(5, 0, "minecraft:emerald", new TradeFileDefinition("Daily", Type.QUEST,
                        new TradeTerms(0, List.of()), 0, List.of(), 3))));
        var file = Files.writeString(directory.resolve("limited.conf"), writer.write(definition));
        assertEquals(3, reader.read(file, NpcDefinitionReader.Format.HOCON).offers().getFirst().definition().limit());
    }
}
