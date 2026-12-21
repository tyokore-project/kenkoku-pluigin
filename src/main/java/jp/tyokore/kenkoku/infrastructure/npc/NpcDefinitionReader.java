package jp.tyokore.kenkoku.infrastructure.npc;

import com.typesafe.config.ConfigException;
import com.typesafe.config.ConfigFactory;
import com.typesafe.config.ConfigIncludeContext;
import com.typesafe.config.ConfigIncluder;
import com.typesafe.config.ConfigIncluderClasspath;
import com.typesafe.config.ConfigIncluderFile;
import com.typesafe.config.ConfigIncluderURL;
import com.typesafe.config.ConfigList;
import com.typesafe.config.ConfigObject;
import com.typesafe.config.ConfigParseOptions;
import com.typesafe.config.ConfigResolveOptions;
import com.typesafe.config.ConfigSyntax;
import com.typesafe.config.ConfigValue;
import com.typesafe.config.ConfigValueType;
import com.typesafe.config.ConfigValueFactory;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import org.yaml.snakeyaml.Yaml;

public final class NpcDefinitionReader {
    public enum Format { HOCON, JSON, YAML }

    /** One trade definition file: the ID is optional and allocated by the caller. */
    public record TradeFile(Integer id, TradeFileDefinition definition) {}

    public NpcFileDefinition read(Path file, Format format) throws IOException {
        try {
            return decode(parse(file, format));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    public TradeFile readTrade(Path file, Format format) throws IOException {
        try {
            var row = new Fields(parse(file, format));
            row.allow("id", "title", "type", "costs", "rewards", "limit");
            var costs = row.object("costs");
            var rewards = row.object("rewards");
            var trade = new TradeFileDefinition(row.text("title"),
                    type(TradeFileDefinition.Type.class, row.text("type")),
                    new TradeTerms(currency(costs), items(costs)), currency(rewards), items(rewards),
                    row.integer("limit", null));
            return new TradeFile(row.integer("id", null), trade);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    /** Parses one definition file with the adopted config parsers. */
    public static ConfigObject parse(Path file, Format format) throws IOException {
        var options = ConfigParseOptions.defaults()
                .setOriginDescription(file.getFileName().toString()).setIncluder(new NoIncludes());
        var text = Files.readString(file);
        try {
            return switch (format) {
                case HOCON -> ConfigFactory.parseString(text, options.setSyntax(ConfigSyntax.CONF))
                        .resolve(ConfigResolveOptions.noSystem()).root();
                case JSON -> ConfigFactory.parseString(text, options.setSyntax(ConfigSyntax.JSON))
                        .resolve(ConfigResolveOptions.noSystem()).root();
                case YAML -> yaml(text);
            };
        } catch (ConfigException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    private static ConfigObject yaml(String text) {
        Object loaded = new Yaml().load(text);
        if (!(loaded instanceof java.util.Map<?, ?>)) throw new IllegalArgumentException("NPC YAML must be an object");
        return (ConfigObject) ConfigValueFactory.fromAnyRef(loaded);
    }

    static NpcFileDefinition decode(ConfigObject root) {
        var npc = new Fields(root);
        npc.allow("id", "name", "type", "skin", "level", "profession", "trades", "option");
        String type = npc.text("type", "trade");
        return new NpcFileDefinition(npc.integer("id", null), npc.text("name"), type(NpcFileDefinition.Type.class, type),
                npc.text("skin", null), npc.integer("level", 1), npc.text("profession", null),
                npc.rows("trades").stream().map(NpcDefinitionReader::offer).toList(),
                npc.has("option") ? option(npc.object("option")) : NpcFileDefinition.Option.EMPTY);
    }

    private static NpcFileDefinition.Option option(Fields option) {
        option.allow("point_radius", "distance_pricing", "base_fee", "per_block", "rank_step");
        Integer baseFee = option.integer("base_fee", null);
        Integer rankStep = option.integer("rank_step", null);
        return new NpcFileDefinition.Option(option.decimal("point_radius", null),
                option.bool("distance_pricing", null),
                baseFee == null ? null : baseFee.longValue(),
                option.decimal("per_block", null),
                rankStep == null ? null : rankStep.longValue());
    }

    private static Offer offer(Fields row) {
        row.allow("id", "slot", "view_item_id", "view_name", "title", "type", "costs", "rewards", "limit");
        Integer id = row.integer("id", null);
        int slot = row.integer("slot");
        String viewItem = row.text("view_item_id");
        String viewName = row.nullableText("view_name");
        var keys = row.values.keySet();
        // view_name is display-only, so a reference row may carry it in addition to the three identity keys.
        if (keys.equals(Set.of("id", "slot", "view_item_id")) || keys.equals(Set.of("id", "slot", "view_item_id", "view_name"))) {
            return new Offer(id, slot, viewItem, viewName, null);
        }
        var costs = row.object("costs");
        var rewards = row.object("rewards");
        var trade = new TradeFileDefinition(row.text("title"), type(TradeFileDefinition.Type.class, row.text("type")),
                new TradeTerms(currency(costs), items(costs)), currency(rewards), items(rewards), row.integer("limit", null));
        return new Offer(id, slot, viewItem, viewName, trade);
    }

    private static long currency(Fields terms) {
        terms.allow("currency", "items");
        return terms.number("currency", 0L);
    }

    private static List<ItemAmount> items(Fields terms) {
        return terms.rows("items").stream().map(item -> {
            item.allow("id", "amount");
            return new ItemAmount(item.text("id"), item.integer("amount"));
        }).toList();
    }

    private static <E extends Enum<E>> E type(Class<E> kind, String value) {
        return Enum.valueOf(kind, value.toUpperCase(Locale.ROOT));
    }

    private record Fields(ConfigObject values) {
        void allow(String... fields) {
            var allowed = Set.of(fields);
            for (String field : values.keySet()) {
                if (!allowed.contains(field)) throw invalid(field, "unknown field");
            }
        }

        String text(String key) {
            if (!values.containsKey(key)) throw invalid(key, "required field");
            return text(key, null);
        }

        String text(String key, String defaultValue) {
            ConfigValue field = values.get(key);
            if (field == null) return defaultValue;
            if (field.valueType() == ConfigValueType.NULL) throw invalid(key, "expected text");
            if (field.unwrapped() instanceof String value) return value;
            throw invalid(key, "expected text");
        }

        // Only view_name may be written as an explicit null; it then means unspecified.
        String nullableText(String key) {
            ConfigValue field = values.get(key);
            if (field == null || field.valueType() == ConfigValueType.NULL) return null;
            if (field.unwrapped() instanceof String value) return value;
            throw invalid(key, "expected text");
        }

        int integer(String key) {
            if (!values.containsKey(key)) throw invalid(key, "required field");
            return integer(key, null);
        }

        Integer integer(String key, Integer defaultValue) {
            if (!values.containsKey(key)) return defaultValue;
            long value = number(key, 0);
            if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) throw invalid(key, "integer outside allowed range");
            return (int) value;
        }

        boolean has(String key) {
            return values.containsKey(key);
        }

        Double decimal(String key, Double defaultValue) {
            ConfigValue field = values.get(key);
            if (field == null) return defaultValue;
            if (field.valueType() != ConfigValueType.NUMBER) throw invalid(key, "expected a number");
            return ((Number) field.unwrapped()).doubleValue();
        }

        Boolean bool(String key, Boolean defaultValue) {
            ConfigValue field = values.get(key);
            if (field == null) return defaultValue;
            if (field.valueType() != ConfigValueType.BOOLEAN) throw invalid(key, "expected true or false");
            return (Boolean) field.unwrapped();
        }

        long number(String key, long defaultValue) {
            ConfigValue field = values.get(key);
            if (field == null) return defaultValue;
            if (field.valueType() != ConfigValueType.NUMBER) throw invalid(key, "expected a 64-bit integer");
            try {
                // Config preserves the source text for string conversion even if its numeric value was rounded.
                return Long.parseLong(values.toConfig().getString(key));
            } catch (NumberFormatException e) {
                throw invalid(key, "expected an integer in decimal notation");
            }
        }

        Fields object(String key) {
            ConfigValue field = values.get(key);
            if (field == null) return new Fields(ConfigFactory.empty().root());
            if (field instanceof ConfigObject object) return new Fields(object);
            throw invalid(key, "expected an object");
        }

        List<Fields> rows(String key) {
            ConfigValue field = values.get(key);
            if (field == null) return List.of();
            if (field instanceof ConfigList list) {
                return list.stream().map(value -> {
                    if (value instanceof ConfigObject object) return new Fields(object);
                    throw invalid(key, "expected a list of objects");
                }).toList();
            }
            throw invalid(key, "expected a list");
        }

        IllegalArgumentException invalid(String key, String reason) {
            return new IllegalArgumentException(values.origin().description() + ", " + key + ": " + reason);
        }
    }

    private static final class NoIncludes implements ConfigIncluder, ConfigIncluderFile, ConfigIncluderClasspath, ConfigIncluderURL {
        private ConfigObject reject() { throw new IllegalArgumentException("NPC definitions must be contained in one file"); }
        @Override public ConfigIncluder withFallback(ConfigIncluder fallback) { return this; }
        @Override public ConfigObject include(ConfigIncludeContext context, String what) { return reject(); }
        @Override public ConfigObject includeFile(ConfigIncludeContext context, File what) { return reject(); }
        @Override public ConfigObject includeResources(ConfigIncludeContext context, String what) { return reject(); }
        @Override public ConfigObject includeURL(ConfigIncludeContext context, URL what) { return reject(); }
    }
}
