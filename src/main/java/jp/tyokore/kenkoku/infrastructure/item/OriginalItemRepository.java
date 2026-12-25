package jp.tyokore.kenkoku.infrastructure.item;

import com.typesafe.config.ConfigList;
import com.typesafe.config.ConfigObject;
import com.typesafe.config.ConfigValue;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Definition;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Enchantment;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import org.bukkit.Material;

/** Stores original item definitions and converts them to and from their config form. */
public final class OriginalItemRepository {
    private final JdbcStore store;

    public OriginalItemRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS original_items (
                        id INTEGER PRIMARY KEY CHECK(id > 0),
                        identifier VARCHAR(255) NOT NULL UNIQUE,
                        material TEXT NOT NULL,
                        display_name TEXT NOT NULL
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS original_item_lore (
                        item_id INTEGER NOT NULL REFERENCES original_items(id) ON DELETE CASCADE,
                        position INTEGER NOT NULL CHECK(position >= 0),
                        line TEXT NOT NULL,
                        PRIMARY KEY (item_id, position)
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS original_item_data (
                        item_id INTEGER NOT NULL REFERENCES original_items(id) ON DELETE CASCADE,
                        data_key VARCHAR(255) NOT NULL,
                        data_value TEXT NOT NULL,
                        PRIMARY KEY (item_id, data_key)
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS original_item_enchants (
                        item_id INTEGER NOT NULL REFERENCES original_items(id) ON DELETE CASCADE,
                        enchant_key VARCHAR(255) NOT NULL,
                        level INTEGER NOT NULL CHECK(level BETWEEN 1 AND 255),
                        PRIMARY KEY (item_id, enchant_key)
                    )
                    """);
            }
            return null;
        });
    }

    /** Saves one definition, replacing everything stored under its ID. */
    public void save(Definition definition) throws SQLException {
        Objects.requireNonNull(definition);
        if (Material.matchMaterial(definition.material()) == null) {
            throw new IllegalArgumentException("Unknown material " + definition.material());
        }
        store.transaction(connection -> {
            // Update first: an upsert on the ID would abort when the unique identifier conflicts with the same row.
            int updated;
            try (var statement = connection.prepareStatement(
                    "UPDATE original_items SET identifier = ?, material = ?, display_name = ? WHERE id = ?")) {
                statement.setString(1, definition.identifier());
                statement.setString(2, definition.material());
                statement.setString(3, definition.displayName());
                statement.setInt(4, definition.id());
                updated = statement.executeUpdate();
            }
            if (updated == 0) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO original_items (id, identifier, material, display_name) VALUES (?, ?, ?, ?)")) {
                    statement.setInt(1, definition.id());
                    statement.setString(2, definition.identifier());
                    statement.setString(3, definition.material());
                    statement.setString(4, definition.displayName());
                    statement.executeUpdate();
                }
            }
            for (String table : List.of("original_item_lore", "original_item_data", "original_item_enchants")) {
                try (var statement = connection.prepareStatement(
                        "DELETE FROM " + table + " WHERE item_id = ?")) {
                    statement.setInt(1, definition.id());
                    statement.executeUpdate();
                }
            }
            for (int position = 0; position < definition.lore().size(); position++) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO original_item_lore (item_id, position, line) VALUES (?, ?, ?)")) {
                    statement.setInt(1, definition.id());
                    statement.setInt(2, position);
                    statement.setString(3, definition.lore().get(position));
                    statement.executeUpdate();
                }
            }
            for (var entry : definition.customData().entrySet()) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO original_item_data (item_id, data_key, data_value) VALUES (?, ?, ?)")) {
                    statement.setInt(1, definition.id());
                    statement.setString(2, entry.getKey());
                    statement.setString(3, entry.getValue());
                    statement.executeUpdate();
                }
            }
            for (Enchantment enchantment : definition.enchantments()) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO original_item_enchants (item_id, enchant_key, level) VALUES (?, ?, ?)")) {
                    statement.setInt(1, definition.id());
                    statement.setString(2, enchantment.key());
                    statement.setInt(3, enchantment.level());
                    statement.executeUpdate();
                }
            }
            return null;
        });
    }

    public Optional<Definition> find(int id) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Item ID must be positive");
        return store.execute(connection -> read(connection, id));
    }

    public Optional<Definition> find(String identifier) throws SQLException {
        Objects.requireNonNull(identifier);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement("SELECT id FROM original_items WHERE identifier = ?")) {
                statement.setString(1, identifier);
                try (var result = statement.executeQuery()) {
                    return result.next() ? read(connection, result.getInt(1)) : Optional.empty();
                }
            }
        });
    }

    /** One query per table for all custom items used on a trade screen. */
    public Map<String, Definition> forDisplay(java.util.Set<String> identifiers) throws SQLException {
        if (identifiers.isEmpty()) return Map.of();
        return store.execute(connection -> {
            String filter = " WHERE identifier IN (" + String.join(",", java.util.Collections.nCopies(identifiers.size(), "?")) + ")";
            String children = " WHERE item_id IN (SELECT id FROM original_items" + filter + ")";
            var lore = new LinkedHashMap<Integer, List<String>>();
            var data = new LinkedHashMap<Integer, Map<String, String>>();
            var enchants = new LinkedHashMap<Integer, List<Enchantment>>();
            try (var statement = connection.prepareStatement("SELECT item_id, line FROM original_item_lore"
                    + children + " ORDER BY item_id, position")) {
                bindNames(statement, identifiers);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) lore.computeIfAbsent(rows.getInt(1), k -> new ArrayList<>()).add(rows.getString(2));
                }
            }
            try (var statement = connection.prepareStatement("SELECT item_id, data_key, data_value FROM original_item_data"
                    + children + " ORDER BY item_id, data_key")) {
                bindNames(statement, identifiers);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) data.computeIfAbsent(rows.getInt(1), k -> new LinkedHashMap<>())
                            .put(rows.getString(2), rows.getString(3));
                }
            }
            try (var statement = connection.prepareStatement("SELECT item_id, enchant_key, level FROM original_item_enchants"
                    + children + " ORDER BY item_id, enchant_key")) {
                bindNames(statement, identifiers);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) enchants.computeIfAbsent(rows.getInt(1), k -> new ArrayList<>())
                            .add(new Enchantment(rows.getString(2), rows.getInt(3)));
                }
            }
            var definitions = new LinkedHashMap<String, Definition>();
            try (var statement = connection.prepareStatement("SELECT id, identifier, material, display_name FROM original_items" + filter)) {
                bindNames(statement, identifiers);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        int id = rows.getInt(1);
                        definitions.put(rows.getString(2), new Definition(id, rows.getString(2), rows.getString(3), rows.getString(4),
                                lore.getOrDefault(id, List.of()), data.getOrDefault(id, Map.of()), enchants.getOrDefault(id, List.of())));
                    }
                }
            }
            return definitions;
        });
    }

    private static void bindNames(java.sql.PreparedStatement statement, java.util.Set<String> names) throws SQLException {
        int index = 1;
        for (String name : names) statement.setString(index++, name);
    }

    public List<Integer> ids() throws SQLException {
        return store.execute(connection -> {
            var ids = new ArrayList<Integer>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery("SELECT id FROM original_items ORDER BY id")) {
                while (result.next()) ids.add(result.getInt(1));
            }
            return ids;
        });
    }

    public OriginalItemDefinitions all() throws SQLException {
        return store.execute(connection -> {
            var definitions = new ArrayList<Definition>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery("SELECT id FROM original_items ORDER BY id")) {
                while (result.next()) {
                    var definition = read(connection, result.getInt(1));
                    definition.ifPresent(definitions::add);
                }
            }
            return new OriginalItemDefinitions(definitions);
        });
    }

    private static Optional<Definition> read(Connection connection, int id) throws SQLException {
        String identifier;
        String material;
        String displayName;
        try (var statement = connection.prepareStatement(
                "SELECT identifier, material, display_name FROM original_items WHERE id = ?")) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                if (!result.next()) return Optional.empty();
                identifier = result.getString(1);
                material = result.getString(2);
                displayName = result.getString(3);
            }
        }
        var lore = new ArrayList<String>();
        try (var statement = connection.prepareStatement(
                "SELECT line FROM original_item_lore WHERE item_id = ? ORDER BY position")) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                while (result.next()) lore.add(result.getString(1));
            }
        }
        var customData = new LinkedHashMap<String, String>();
        try (var statement = connection.prepareStatement(
                "SELECT data_key, data_value FROM original_item_data WHERE item_id = ? ORDER BY data_key")) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                while (result.next()) customData.put(result.getString(1), result.getString(2));
            }
        }
        var enchantments = new ArrayList<Enchantment>();
        try (var statement = connection.prepareStatement(
                "SELECT enchant_key, level FROM original_item_enchants WHERE item_id = ? ORDER BY enchant_key")) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                while (result.next()) enchantments.add(new Enchantment(result.getString(1), result.getInt(2)));
            }
        }
        return Optional.of(new Definition(id, identifier, material, displayName, lore, customData, enchantments));
    }

    /** The definition as a config tree for the selected output format. */
    public Map<String, Object> toConfig(Definition definition) {
        Objects.requireNonNull(definition);
        var root = new LinkedHashMap<String, Object>();
        root.put("id", definition.id());
        root.put("identifier", definition.identifier());
        root.put("material", definition.material());
        root.put("display_name", definition.displayName());
        root.put("lore", definition.lore());
        root.put("custom_data", definition.customData());
        root.put("enchantments", definition.enchantments().stream()
                .map(enchantment -> Map.of("key", enchantment.key(), "level", enchantment.level())).toList());
        return root;
    }

    /** Reads one definition back from the adopted config parser. */
    public static Definition fromConfig(ConfigObject root) {
        Objects.requireNonNull(root);
        int id = number(root, "id");
        var lore = new ArrayList<String>();
        if (root.get("lore") instanceof ConfigList list) {
            for (ConfigValue value : list) lore.add(String.valueOf(value.unwrapped()));
        }
        var customData = new LinkedHashMap<String, String>();
        if (root.get("custom_data") instanceof ConfigObject data) {
            for (var entry : data.entrySet()) customData.put(entry.getKey(), String.valueOf(entry.getValue().unwrapped()));
        }
        var enchantments = new ArrayList<Enchantment>();
        if (root.get("enchantments") instanceof ConfigList list) {
            for (ConfigValue value : list) {
                if (!(value instanceof ConfigObject enchantment)) {
                    throw new IllegalArgumentException("enchantments: expected objects");
                }
                enchantments.add(new Enchantment(
                        String.valueOf(enchantment.get("key").unwrapped()),
                        ((Number) enchantment.get("level").unwrapped()).intValue()));
            }
        }
        return new Definition(id, text(root, "identifier"), text(root, "material"), text(root, "display_name"),
                lore, customData, enchantments);
    }

    private static String text(ConfigObject root, String key) {
        if (root.get(key) == null || !(root.get(key).unwrapped() instanceof String value)) {
            throw new IllegalArgumentException(key + " is required");
        }
        return value;
    }

    private static int number(ConfigObject root, String key) {
        if (root.get(key) == null || !(root.get(key).unwrapped() instanceof Number value)) {
            throw new IllegalArgumentException(key + " is required");
        }
        return value.intValue();
    }
}
