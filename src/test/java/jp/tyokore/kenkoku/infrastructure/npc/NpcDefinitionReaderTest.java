package jp.tyokore.kenkoku.infrastructure.npc;

import java.nio.file.Files;
import java.nio.file.Path;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NpcDefinitionReaderTest {
    @TempDir Path directory;
    private final NpcDefinitionReader reader = new NpcDefinitionReader();

    @Test void readsTradeFiles() throws Exception {
        var hocon = Files.writeString(directory.resolve("stone.conf"), """
                id = 10
                title = "石の納品"
                type = quest
                costs = { currency = 10, items = [ { id = "minecraft:stone", amount = 2 } ] }
                rewards = { currency = 15 }
                """);
        var trade = reader.readTrade(hocon, NpcDefinitionReader.Format.HOCON);

        assertEquals(10, trade.id());
        assertEquals("石の納品", trade.definition().title());
        assertEquals(10, trade.definition().costs().currencyCost());
        assertEquals(1, trade.definition().limit());

        var invalid = Files.writeString(directory.resolve("bad.conf"), "id = 1\nunknown = true");
        assertThrows(IllegalArgumentException.class,
                () -> reader.readTrade(invalid, NpcDefinitionReader.Format.HOCON));
    }

    @Test void readsTheOptionObject() throws Exception {
        var file = Files.writeString(directory.resolve("guide.conf"), """
                id = 2
                name = "案内人"
                type = teleport
                option = { point_radius = -1, distance_pricing = false }
                """);
        var npc = reader.read(file, NpcDefinitionReader.Format.HOCON);

        assertEquals(new NpcFileDefinition.Option(-1.0, false), npc.option());
        assertEquals(-1, npc.option().effectivePointRadius());
        assertFalse(npc.option().effectiveDistancePricing());

        var invalid = Files.writeString(directory.resolve("bad-option.conf"), """
                id = 3
                name = "誤り"
                type = teleport
                option = { unknown = 1 }
                """);
        assertThrows(IllegalArgumentException.class,
                () -> reader.read(invalid, NpcDefinitionReader.Format.HOCON));
    }

    @Test void readsYamlIntoTheSameModel() throws Exception {
        var yaml = Files.writeString(directory.resolve("merchant.yml"), """
                id: 8
                name: 商人
                type: trade
                trades:
                  - id: 12
                    slot: 1
                    view_item_id: minecraft:emerald
                    title: 収集
                    type: quest
                    costs:
                      currency: 9007199254740993
                      items:
                        - id: minecraft:stone
                          amount: 2
                    rewards:
                      currency: 15
                """);
        var definition = reader.read(yaml, NpcDefinitionReader.Format.YAML);
        assertEquals(8, definition.id());
        assertEquals("商人", definition.name());
        var offer = definition.offers().getFirst();
        assertEquals(12, offer.tradeId());
        assertEquals(9007199254740993L, offer.definition().costs().currencyCost());
        assertEquals(2, offer.definition().costs().items().getFirst().amount());
        assertEquals(15, offer.definition().currencyReward());
    }

    @Test void readsHoconAndJsonIntoTheSameModel() throws Exception {
        var hocon = Files.writeString(directory.resolve("merchant.conf"), """
                id = 8
                name = 商人
                trades = [
                  { id = 12, slot = 1, view_item_id = "minecraft:emerald", title = 収集, type = quest,
                    costs = { currency = 9007199254740993, items = [{id = "minecraft:stone", amount = 2}] },
                    rewards = { currency = 15 } },
                  { id = 13, slot = 2, view_item_id = "minecraft:paper" }
                ]
                """);
        var json = Files.writeString(directory.resolve("merchant.json"), """
                {
                  "id": 8, "name": "商人",
                  "trades": [
                    {"id": 12, "slot": 1, "view_item_id": "minecraft:emerald", "title": "収集", "type": "quest",
                     "costs": {"currency": 9007199254740993, "items": [{"id": "minecraft:stone", "amount": 2}]},
                     "rewards": {"currency": 15}},
                    {"id": 13, "slot": 2, "view_item_id": "minecraft:paper"}
                  ]
                }
                """);
        var definition = reader.read(hocon, NpcDefinitionReader.Format.HOCON);
        assertEquals(definition, reader.read(json, NpcDefinitionReader.Format.JSON));
        assertEquals(NpcFileDefinition.Type.TRADE, definition.type());
        var offer = definition.offers().getFirst();
        assertEquals(TradeFileDefinition.Type.QUEST, offer.definition().type());
        assertEquals(9007199254740993L, offer.definition().costs().currencyCost());
        assertEquals(15L, offer.definition().currencyReward());
        assertNull(definition.offers().getLast().definition());
    }

    @Test void readsViewNameOnReferenceAndInlineRows() throws Exception {
        var hocon = Files.writeString(directory.resolve("view.conf"), """
                id = 8
                name = 商人
                trades = [
                  { id = 12, slot = 1, view_item_id = "minecraft:emerald", view_name = 収集,
                    title = 収集, type = quest, costs = { currency = 1 } },
                  { id = 13, slot = 2, view_item_id = "minecraft:paper", view_name = "別名表示" },
                  { id = 14, slot = 3, view_item_id = "minecraft:stick" }
                ]
                """);
        var json = Files.writeString(directory.resolve("view.json"), """
                {"id": 8, "name": "商人", "trades": [
                  {"id": 12, "slot": 1, "view_item_id": "minecraft:emerald", "view_name": "収集",
                   "title": "収集", "type": "quest", "costs": {"currency": 1}},
                  {"id": 13, "slot": 2, "view_item_id": "minecraft:paper", "view_name": "別名表示"},
                  {"id": 14, "slot": 3, "view_item_id": "minecraft:stick"}
                ]}
                """);
        var fromHocon = reader.read(hocon, NpcDefinitionReader.Format.HOCON);
        assertEquals(fromHocon, reader.read(json, NpcDefinitionReader.Format.JSON));
        // A view_name equal to the title is kept distinct from an unspecified (null) one.
        assertEquals("収集", fromHocon.offers().get(0).viewName());
        assertEquals("収集", fromHocon.offers().get(0).definition().title());
        // view_name alone does not turn a reference row into an inline definition.
        assertNull(fromHocon.offers().get(1).definition());
        assertEquals("別名表示", fromHocon.offers().get(1).viewName());
        assertNull(fromHocon.offers().get(2).viewName());
        assertNull(fromHocon.offers().get(2).definition());
    }

    @Test void explicitNullIsUnspecifedOnlyForViewName() throws Exception {
        var file = directory.resolve("nulls.json");
        Files.writeString(file, """
                {"name": "商人", "trades": [
                  {"id": 12, "slot": 1, "view_item_id": "minecraft:emerald", "view_name": null,
                   "title": "収集", "type": "quest", "costs": {"currency": 1}},
                  {"id": 13, "slot": 2, "view_item_id": "minecraft:paper", "view_name": null}
                ]}
                """);
        var definition = reader.read(file, NpcDefinitionReader.Format.JSON);
        assertNull(definition.offers().get(0).viewName());
        assertNull(definition.offers().get(1).viewName());

        for (String content : new String[]{
                "{\"name\": \"Trader\", \"type\": null}",
                "{\"name\": \"Trader\", \"skin\": null}",
                "{\"name\": \"Trader\", \"profession\": null}",
                "{\"name\": null}",
                "{\"name\": \"Trader\", \"trades\": [{\"slot\": 0, \"view_item_id\": null}]}",
                "{\"name\": \"Trader\", \"trades\": [{\"slot\": 0, \"view_item_id\": \"minecraft:paper\", \"title\": null, \"type\": \"quest\"}]}",
                "{\"name\": \"Trader\", \"trades\": [{\"slot\": 0, \"view_item_id\": \"minecraft:paper\", \"title\": \"Quest\", \"type\": null}]}"}) {
            Files.writeString(file, content);
            assertThrows(IllegalArgumentException.class,
                    () -> reader.read(file, NpcDefinitionReader.Format.JSON), content);
        }
    }

    @Test void rejectsMalformedMissingAndLossyValues() throws Exception {
        var file = directory.resolve("invalid.conf");
        for (String content : new String[]{
                "name = [", "id = 2", "name = Trader\nid = 1.5", "name = Trader\nid = \"2\"",
                "name = Trader\nid = 1.0", "name = Trader\nid = 1e0",
                "name = Trader\nid = 2147483648", "name = Trader\nlevle = 2",
                "name = Trader\ninclude file(\"other.conf\")"}) {
            Files.writeString(file, content);
            assertThrows(IllegalArgumentException.class, () -> reader.read(file, NpcDefinitionReader.Format.HOCON), content);
        }
        assertThrows(IllegalArgumentException.class, () -> reader.read(
                Files.writeString(file, "name = Trader"), NpcDefinitionReader.Format.JSON));
    }
    @Test void rejectsExponentThatWouldRoundAnIntegerCurrencyAmount() throws Exception {
        var file = Files.writeString(directory.resolve("invalid.json"), """
                {"name": "Trader", "trades": [{"slot": 0, "view_item_id": "minecraft:paper",
                  "title": "Quest", "type": "quest", "rewards": {"currency": 9.007199254740993e15}}]}
                """);
        assertThrows(IllegalArgumentException.class, () -> reader.read(file, NpcDefinitionReader.Format.JSON));
    }

}
