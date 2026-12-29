package jp.tyokore.kenkoku.domain.item;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;

/** The original item definitions, one per unique identifier. */
public record OriginalItemDefinitions(List<Definition> definitions) {
    public OriginalItemDefinitions {
        definitions = List.copyOf(definitions);
        var ids = new LinkedHashSet<Integer>();
        var identifiers = new LinkedHashSet<String>();
        for (Definition definition : definitions) {
            if (!ids.add(definition.id())) throw new IllegalArgumentException("Duplicate item ID " + definition.id());
            if (!identifiers.add(definition.identifier())) {
                throw new IllegalArgumentException("Duplicate item identifier " + definition.identifier());
            }
        }
    }

    public Optional<Definition> find(String identifier) {
        return definitions.stream().filter(definition -> definition.identifier().equals(identifier)).findFirst();
    }

    /** One item: a vanilla material carrying its own identifier, display and data. */
    public record Definition(int id, String identifier, String material, String displayName,
                             List<String> lore, Map<String, String> customData, List<Enchantment> enchantments) {
        public Definition {
            if (id <= 0) throw new IllegalArgumentException("Item ID must be positive");
            if (identifier == null || !identifier.matches("[a-z][a-z0-9_]*")) {
                throw new IllegalArgumentException("Item identifier must use snake_case");
            }
            TradeTerms.requireItemKey(material);
            if (displayName == null || displayName.isBlank()) {
                throw new IllegalArgumentException("Display name is required");
            }
            lore = List.copyOf(lore);
            customData = Map.copyOf(customData);
            enchantments = List.copyOf(enchantments.stream()
                    .sorted(java.util.Comparator.comparing(Enchantment::key)).toList());
            for (String key : customData.keySet()) TradeTerms.requireItemKey(key);
            var keys = new LinkedHashSet<String>();
            for (Enchantment enchantment : enchantments) {
                if (!keys.add(enchantment.key())) {
                    throw new IllegalArgumentException("Duplicate enchantment " + enchantment.key());
                }
            }
        }
    }

    public record Enchantment(String key, int level) {
        public Enchantment {
            TradeTerms.requireItemKey(key);
            if (level < 1 || level > 255) {
                throw new IllegalArgumentException("Enchantment level must be between 1 and 255");
            }
        }
    }
}
