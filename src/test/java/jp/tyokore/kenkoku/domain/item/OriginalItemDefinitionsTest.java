package jp.tyokore.kenkoku.domain.item;

import com.typesafe.config.ConfigObject;
import com.typesafe.config.ConfigValueFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Definition;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Enchantment;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class OriginalItemDefinitionsTest {
    @TempDir Path directory;

    private final Definition sword = new Definition(5, "miner_potato", "minecraft:diamond_sword", "鉱夫のポテト",
            List.of("説明1", "説明2"),
            Map.of("kenkoku:custom", "value", "kenkoku:other", "x"),
            List.of(new Enchantment("minecraft:sharpness", 5), new Enchantment("minecraft:unbreaking", 2)));

    @Test void rejectsDuplicateIdentifiersAndIds() {
        assertThrows(IllegalArgumentException.class, () -> new OriginalItemDefinitions(List.of(sword,
                new Definition(6, "miner_potato", "minecraft:paper", "x", List.of(), Map.of(), List.of()))));
        assertThrows(IllegalArgumentException.class, () -> new OriginalItemDefinitions(List.of(sword,
                new Definition(5, "other", "minecraft:paper", "x", List.of(), Map.of(), List.of()))));
        assertEquals(Optional.of(sword), new OriginalItemDefinitions(List.of(sword)).find("miner_potato"));
    }

    @Test void validatesFields() {
        assertThrows(IllegalArgumentException.class,
                () -> new Definition(0, "a", "minecraft:paper", "x", List.of(), Map.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new Definition(1, "Bad-Id", "minecraft:paper", "x", List.of(), Map.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new Definition(1, "a", "", "x", List.of(), Map.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new Definition(1, "a", "minecraft:paper", " ", List.of(), Map.of(), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new Definition(1, "a", "minecraft:paper", "x", List.of(), Map.of(),
                        List.of(new Enchantment("minecraft:sharpness", 0))));
    }

    @Test void savesUpdatesAndOutputsOneDefinition() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new OriginalItemRepository(store);
            repository.save(sword);
            assertEquals(sword, repository.find(5).orElseThrow());
            assertEquals(Map.of(sword.identifier(), sword),
                    repository.forDisplay(java.util.Set.of(sword.identifier(), "missing")));

            var updated = new Definition(5, "miner_potato", "minecraft:diamond_sword", "新しい名前",
                    List.of(), Map.of(), List.of());
            repository.save(updated);
            assertEquals(updated, repository.find(5).orElseThrow());
            assertEquals(List.of(updated), repository.all().definitions());

            var tree = repository.toConfig(repository.find(5).orElseThrow());
            var config = (ConfigObject) ConfigValueFactory.fromMap(tree);
            assertEquals(updated, OriginalItemRepository.fromConfig(config));
        }
    }

    @Test void keepsTheWholeDefinitionThroughTheDatabaseAndConfig() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new OriginalItemRepository(store);
            repository.save(sword);
            var stored = repository.find(5).orElseThrow();
            var config = (ConfigObject) ConfigValueFactory.fromMap(repository.toConfig(stored));
            assertEquals(sword, OriginalItemRepository.fromConfig(config));
        }
    }

    @Test void rejectsUnknownMaterials() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repository = new OriginalItemRepository(store);
            assertThrows(IllegalArgumentException.class, () -> repository.save(new Definition(1, "ghost",
                    "minecraft:not_a_real_item", "x", List.of(), Map.of(), List.of())));
        }
    }
}
