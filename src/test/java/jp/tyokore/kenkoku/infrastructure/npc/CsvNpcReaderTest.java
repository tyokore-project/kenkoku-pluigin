package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class CsvNpcReaderTest {
    @TempDir Path directory;
    private static final String HEADER = "kind,id,slot,name,type,view_item_id,skin,level,profession,limit,amount\n";
    private final CsvNpcReader reader = new CsvNpcReader();

    @Test void preservesQuotesLineBreaksIdsAndMultipleComponents() throws Exception {
        var file = Files.writeString(directory.resolve("merchant.csv"), HEADER + """
                npc,8,,"商人, ""東""\",trade,,,2,,,
                trade,12,1,"1行
                2行",quest,minecraft:emerald,,,,2,
                cost,,1,,,,,,,,50
                cost,minecraft:stone,1,,,,,,,,2
                cost,original_pass,1,,,,,,,,1
                reward,minecraft:paper,1,,,,,,,,4
                reward,minecraft:iron_ingot,1,,,,,,,,1
                reward,,1,,,,,,,,10
                reference,18,4,,,minecraft:paper,,,,,
                """);
        var definition = reader.read(file);
        assertEquals("商人, \"東\"", definition.name());
        assertEquals(8, definition.id());
        var offer = definition.offers().getFirst();
        assertEquals(12, offer.tradeId());
        var trade = offer.definition();
        assertEquals("1行\n2行", trade.title());
        assertEquals(50L, trade.costs().currencyCost());
        assertEquals(10L, trade.currencyReward());
        assertEquals(List.of(new ItemAmount("minecraft:stone", 2), new ItemAmount("original_pass", 1)), trade.costs().items());
        assertEquals(List.of(new ItemAmount("minecraft:paper", 4), new ItemAmount("minecraft:iron_ingot", 1)), trade.itemRewards());
        assertEquals(18, definition.offers().getLast().tradeId());
        assertNull(definition.offers().getLast().definition());
        // The old header has no view_name column: both rows read as unspecified (null).
        assertNull(offer.viewName());
        assertNull(definition.offers().getLast().viewName());
    }

    @Test void rejectsTheWholeDefinitionWhenAnyRowIsInvalid() throws Exception {
        var file = directory.resolve("invalid.csv");
        String npc = "npc,8,,Merchant,trade,,,,,,\n";
        String trade = "trade,12,1,Quest,quest,minecraft:emerald,,,,,\n";
        for (String invalid : List.of("cost,minecraft:stone,2,,,,,,,,1\n",
                "cost,minecraft:stone,1,,,,,,,,oops\n", "reward,,1,,,,,,,,1,extra\n",
                "reward,,1,,,,,,,,1\nreward,,1,,,,,,,,2\n", "trade,13,1,Other,quest,minecraft:paper,,,,,\n")) {
            Files.writeString(file, HEADER + npc + trade + invalid);
            assertThrows(IllegalArgumentException.class, () -> reader.read(file), invalid);
        }
    }
}
