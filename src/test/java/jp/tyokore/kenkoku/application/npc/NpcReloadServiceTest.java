package jp.tyokore.kenkoku.application.npc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import jp.tyokore.kenkoku.application.npc.NpcReloadService.Failure;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class NpcReloadServiceTest {
    @TempDir Path directory;

    @Test void appliesValidNpcsAndReportsInvalidOnesWithoutPartialUpdates() throws Exception {
        Path files = Files.createDirectories(directory.resolve("npcs"));
        Files.writeString(files.resolve("trader.conf"), """
                id = 1
                name = "Trader"
                type = trade
                trades = [
                  { id = 5, slot = 0, view_item_id = "minecraft:emerald", view_name = "表示用Quest", title = "Quest", type = quest,
                    costs = { currency = 10 }, rewards = { currency = 3 } }
                ]
                """);
        Files.writeString(files.resolve("broken.conf"), """
                id = 2
                name = "Broken"
                type = trade
                trades = [
                  { id = 9, slot = 0, view_item_id = "minecraft:paper", title = "Inline", type = sell, costs = { currency = 1 } },
                  { id = 99, slot = 1, view_item_id = "minecraft:stick" }
                ]
                """);
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(repository, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));

            var result = service.reload(files, "hocon");

            assertEquals(List.of(1), result.applied());
            assertEquals(List.of("broken.conf"), result.failed().stream().map(Failure::file).toList());
            assertEquals("Trader", repository.npc(1).orElseThrow().name());
            assertTrue(repository.npc(2).isEmpty());
            assertTrue(repository.trade(9).isEmpty());
            assertTrue(repository.trade(5).isPresent());
            assertEquals("表示用Quest", repository.npc(1).orElseThrow().offers().getFirst().viewName());
        }
    }

    @Test void keepsAllocatedIdsAcrossReloads() throws Exception {
        Path files = Files.createDirectories(directory.resolve("npcs"));
        Files.writeString(files.resolve("new.json"), """
                { "name": "NewNpc", "type": "trade",
                  "trades": [ { "slot": 0, "view_item_id": "minecraft:emerald", "title": "Quest", "type": "quest",
                                "costs": { "currency": 1 } } ] }
                """);
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(repository, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));

            assertEquals(List.of(1), service.reload(files, "json").applied());
            assertEquals(List.of(1), service.reload(files, "json").applied());

            assertEquals(List.of(1), repository.npcIds());
            assertEquals(List.of(1), repository.tradeIds());
            assertEquals(1, repository.npc(1).orElseThrow().offers().getFirst().tradeId());
        }
    }

    @Test void keepsAllocatedIdsAcrossRestarts() throws Exception {
        Path files = Files.createDirectories(directory.resolve("npcs"));
        Files.writeString(files.resolve("new.conf"), """
                name = "NewNpc"
                type = trade
                trades = [ { slot = 0, view_item_id = "minecraft:emerald", title = "Quest", type = quest,
                             costs = { currency = 1 } } ]
                """);
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(repository, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));
            var second = service.reload(files, "hocon");
            assertEquals(List.of(1), second.applied(), () -> "failed: " + second.failed());
        }
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(repository, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));
            var second = service.reload(files, "hocon");
            assertEquals(List.of(1), second.applied(), () -> "failed: " + second.failed());
            assertEquals(List.of(1), repository.npcIds());
            assertEquals(List.of(1), repository.tradeIds());
        }
    }

    @Test void reloadsTradesBeforeNpcReferences() throws Exception {
        Path trades = Files.createDirectories(directory.resolve("trades"));
        Path npcs = Files.createDirectories(directory.resolve("npcs"));
        Files.writeString(trades.resolve("stone-delivery.conf"), """
                id = 10
                title = "石の納品"
                type = quest
                costs = { currency = 1 }
                """);
        Files.writeString(npcs.resolve("trader.conf"), """
                id = 1
                name = "Trader"
                trades = [ { id = 10, slot = 0, view_item_id = "minecraft:emerald" } ]
                """);
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(repository, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));

            assertEquals(List.of(10), service.reloadTrades(trades, "hocon").applied());
            assertEquals(List.of(1), service.reload(npcs, "hocon").applied());

            assertTrue(repository.trade(10).isPresent());
            assertEquals(10, repository.npc(1).orElseThrow().offers().getFirst().tradeId());
        }
    }

    @Test void reloadsOriginalItemFilesAndReportsInvalidOnes() throws Exception {
        Path items = Files.createDirectories(directory.resolve("items"));
        Files.writeString(items.resolve("miner_potato.conf"), """
                id = 1
                identifier = "miner_potato"
                material = "minecraft:potato"
                display_name = "鉱夫のポテト"
                """);
        Files.writeString(items.resolve("broken.conf"), """
                id = 2
                identifier = "broken"
                material = "minecraft:not_a_real_item"
                display_name = "壊れ"
                """);
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var itemRepository = new OriginalItemRepository(store);
            var service = new NpcReloadService(repository, itemRepository,
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));

            var result = service.reloadItems(items, "hocon");

            assertEquals(List.of(1), result.applied());
            assertEquals(List.of("broken.conf"),
                    result.failed().stream().map(NpcReloadService.Failure::file).toList());
            assertEquals("miner_potato", itemRepository.find(1).orElseThrow().identifier());
        }
    }

    @Test void rejectsOriginalItemsThatUseReservedSystemIdentifiers() throws Exception {
        Path items = Files.createDirectories(directory.resolve("items"));
        Files.writeString(items.resolve("miner_potato.conf"), """
                id = 1
                identifier = "miner_potato"
                material = "minecraft:potato"
                display_name = "鉱夫のポテト"
                """);
        Files.writeString(items.resolve("wallet.conf"), """
                id = 2
                identifier = "wallet"
                material = "minecraft:leather_horse_armor"
                display_name = "お財布"
                """);
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var itemRepository = new OriginalItemRepository(store);
            var service = new NpcReloadService(repository, itemRepository,
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));

            var result = service.reloadItems(items, "hocon");

            assertEquals(List.of(1), result.applied());
            assertEquals(List.of("wallet.conf"),
                    result.failed().stream().map(NpcReloadService.Failure::file).toList());
            assertTrue(itemRepository.find("wallet").isEmpty());
            assertEquals("miner_potato", itemRepository.find(1).orElseThrow().identifier());
        }
    }

    @Test void reloadsCountryNamesWithoutTouchingKingsOrDeletion() throws Exception {
        Path countriesDir = Files.createDirectories(directory.resolve("countries"));
        Files.writeString(countriesDir.resolve("kenkoku.conf"), "id = 1\nname = \"建国\"\n");
        Files.writeString(countriesDir.resolve("broken.conf"), "id = 2\n");
        try (var store = JdbcStore.open(directory)) {
            var countryRepository = new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store);
            var king = java.util.UUID.randomUUID();
            countryRepository.save(new jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country(
                    1, "旧名", List.of(king)));
            countryRepository.save(new jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country(
                    2, "削除国", List.of()));
            countryRepository.delete(2);
            var definitions = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(definitions, new OriginalItemRepository(store), countryRepository,
                    new DefinitionReferenceValidator(definitions));

            var result = service.reloadCountries(countriesDir, "hocon");

            assertEquals(List.of(1), result.applied());
            assertEquals(List.of("broken.conf"),
                    result.failed().stream().map(NpcReloadService.Failure::file).toList());
            assertEquals("建国", countryRepository.find(1).orElseThrow().name());
            assertEquals(List.of(king), countryRepository.find(1).orElseThrow().kings());
            assertTrue(countryRepository.find(2).isEmpty());
            assertEquals("削除国", countryRepository.findAny(2).orElseThrow().name());
        }
    }

    @Test void replacesKingsOnlyWhenTheCountryFileListsThem() throws Exception {
        Path countriesDir = Files.createDirectories(directory.resolve("countries"));
        var king = java.util.UUID.randomUUID();
        Files.writeString(countriesDir.resolve("a-with-kings.conf"),
                "id = 1\nname = \"建国\"\nkings = [\"" + king + "\"]\n");
        Files.writeString(countriesDir.resolve("b-name-only.conf"), "id = 2\nname = \"隣国\"\n");
        Files.writeString(countriesDir.resolve("c-bad-kings.conf"),
                "id = 3\nname = \"海国\"\nkings = [\"not-a-uuid\"]\n");
        try (var store = JdbcStore.open(directory)) {
            var countryRepository = new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store);
            var oldKing = java.util.UUID.randomUUID();
            countryRepository.save(new jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country(
                    1, "旧名", List.of(oldKing)));
            countryRepository.save(new jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country(
                    2, "旧名2", List.of(oldKing)));
            var definitions = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(definitions, new OriginalItemRepository(store), countryRepository,
                    new DefinitionReferenceValidator(definitions));

            var result = service.reloadCountries(countriesDir, "hocon");

            assertEquals(List.of(1, 2), result.applied());
            assertEquals(List.of("c-bad-kings.conf"),
                    result.failed().stream().map(NpcReloadService.Failure::file).toList());
            assertEquals(List.of(king), countryRepository.find(1).orElseThrow().kings());
            assertEquals(List.of(oldKing), countryRepository.find(2).orElseThrow().kings());
        }
    }

    @Test void readsOnlyFilesMatchingTheConfiguredFormat() throws Exception {
        Path files = Files.createDirectories(directory.resolve("npcs"));
        Files.writeString(files.resolve("npc.yml"), """
                id: 1
                name: YamlNpc
                type: trade
                trades:
                  - id: 5
                    slot: 0
                    view_item_id: minecraft:emerald
                    title: Quest
                    type: quest
                    costs:
                      currency: 1
                """);
        Files.writeString(files.resolve("ignored.conf"), "this is not { valid hocon");
        Files.writeString(files.resolve("_example.conf"), "this is not { valid hocon either");
        try (var store = JdbcStore.open(directory)) {
            var repository = new NpcDefinitionRepository(store);
            var service = new NpcReloadService(repository, new OriginalItemRepository(store),
                    new jp.tyokore.kenkoku.infrastructure.country.CountryRepository(store),
                    new DefinitionReferenceValidator(repository));
            var result = service.reload(files, "yaml");
            assertEquals(List.of(1), result.applied());
            assertEquals(List.of(), result.failed());
            assertEquals(5, repository.npc(1).orElseThrow().offers().getFirst().tradeId());
        }
    }
}
