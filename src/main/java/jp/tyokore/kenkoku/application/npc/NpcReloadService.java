package jp.tyokore.kenkoku.application.npc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.item.ReservedItemIdentifiers;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import com.typesafe.config.ConfigList;
import com.typesafe.config.ConfigValue;
import com.typesafe.config.ConfigValueFactory;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository.Country;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.npc.CsvNpcReader;
import jp.tyokore.kenkoku.infrastructure.npc.DefinitionIdAllocator;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionReader;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;

/**
 * Re-reads every NPC definition file and applies each valid NPC as a whole.
 * One NPC's failure is reported without aborting the others, and a failing NPC
 * is never partially stored. Keep one instance per server so allocated IDs are
 * retained between reloads; restart persistence is not implemented yet.
 */
public final class NpcReloadService {
    public record Failure(String file, String message) {}

    public record ReloadResult(List<Integer> applied, List<Failure> failed) {
        public ReloadResult {
            applied = List.copyOf(applied);
            failed = List.copyOf(failed);
        }
    }

    private final NpcDefinitionRepository repository;
    private final OriginalItemRepository items;
    private final CountryRepository countries;
    private final DefinitionReferenceValidator validator;
    // Each kind has its own ID space: an NPC, a trade and an item may share a number.
    private final DefinitionIdAllocator npcIds;
    private final DefinitionIdAllocator tradeIds;
    private final DefinitionIdAllocator itemIds;
    private final NpcDefinitionReader reader = new NpcDefinitionReader();
    private final CsvNpcReader csvReader = new CsvNpcReader();

    public NpcReloadService(NpcDefinitionRepository repository, OriginalItemRepository items,
            CountryRepository countries, DefinitionReferenceValidator validator) throws SQLException {
        this.repository = Objects.requireNonNull(repository);
        this.items = Objects.requireNonNull(items);
        this.countries = Objects.requireNonNull(countries);
        this.validator = Objects.requireNonNull(validator);
        var identities = repository.identities();
        this.npcIds = new DefinitionIdAllocator(subset(identities, "npc:"), repository.npcIds());
        this.tradeIds = new DefinitionIdAllocator(subset(identities, "trade"), repository.tradeIds());
        this.itemIds = new DefinitionIdAllocator(subset(identities, "item-file:"), items.ids());
    }

    private static Map<String, Integer> subset(Map<String, Integer> identities, String prefix) {
        var result = new LinkedHashMap<String, Integer>();
        identities.forEach((identity, id) -> {
            if (identity.startsWith(prefix)) result.put(identity, id);
        });
        return result;
    }

    public ReloadResult reload(Path directory, String format) throws IOException, SQLException {
        var applied = new ArrayList<Integer>();
        var failed = new ArrayList<Failure>();
        for (Path file : files(directory, format)) {
            try {
                var resolved = resolve(read(file, format));
                var problems = validator.validate(resolved);
                if (!problems.isEmpty()) {
                    failed.add(new Failure(file.getFileName().toString(), String.join("; ", problems)));
                    continue;
                }
                repository.replace(resolved);
                applied.add(resolved.id());
            } catch (IOException | RuntimeException | SQLException e) {
                failed.add(new Failure(file.getFileName().toString(), e.getMessage()));
            }
        }
        repository.saveIdentities(npcIds.assignments());
        // Inline trades are allocated here too.
        repository.saveIdentities(tradeIds.assignments());
        return new ReloadResult(applied, failed);
    }

    /** Reads every original item definition file and stores each valid one by its ID. */
    public ReloadResult reloadItems(Path directory, String format) throws IOException, SQLException {
        var applied = new ArrayList<Integer>();
        var failed = new ArrayList<Failure>();
        for (Path file : files(directory, format)) {
            try {
                if (format.equals("csv")) throw new IllegalArgumentException("CSV is not supported for item files");
                var root = NpcDefinitionReader.parse(file,
                        NpcDefinitionReader.Format.valueOf(format.toUpperCase(Locale.ROOT)));
                Integer explicitId = root.get("id") == null ? null
                        : ((Number) root.get("id").unwrapped()).intValue();
                int id = itemIds.resolve(identity("item-file", file), explicitId);
                var definition = OriginalItemRepository.fromConfig(
                        root.withValue("id", ConfigValueFactory.fromAnyRef(id)));
                if (ReservedItemIdentifiers.ALL.contains(definition.identifier())) {
                    throw new IllegalArgumentException(
                            "予約済みの識別子です（/kitem give が先に解釈します）: " + definition.identifier());
                }
                items.save(definition);
                applied.add(id);
            } catch (IOException | RuntimeException | SQLException e) {
                failed.add(new Failure(file.getFileName().toString(), e.getMessage()));
            }
        }
        repository.saveIdentities(itemIds.assignments());
        return new ReloadResult(applied, failed);
    }

    /**
     * Reads every country file and stores its master name by ID. The kings are
     * replaced only when the file lists them; nationalities stay untouched.
     */
    public ReloadResult reloadCountries(Path directory, String format) throws IOException, SQLException {
        var applied = new ArrayList<Integer>();
        var failed = new ArrayList<Failure>();
        for (Path file : files(directory, format)) {
            try {
                if (format.equals("csv")) throw new IllegalArgumentException("CSV is not supported for country files");
                var root = NpcDefinitionReader.parse(file,
                        NpcDefinitionReader.Format.valueOf(format.toUpperCase(Locale.ROOT)));
                for (String field : root.keySet()) {
                    if (!Set.of("id", "name", "kings").contains(field)) {
                        throw new IllegalArgumentException(field + ": unknown field");
                    }
                }
                if (root.get("id") == null || !(root.get("id").unwrapped() instanceof Number id)) {
                    throw new IllegalArgumentException("id is required");
                }
                if (root.get("name") == null || !(root.get("name").unwrapped() instanceof String name)) {
                    throw new IllegalArgumentException("name is required");
                }
                if (root.containsKey("kings")) {
                    countries.save(new Country(id.intValue(), name, kings(root.get("kings"))));
                } else {
                    countries.saveName(id.intValue(), name);
                }
                applied.add(id.intValue());
            } catch (IOException | RuntimeException | SQLException e) {
                failed.add(new Failure(file.getFileName().toString(), e.getMessage()));
            }
        }
        return new ReloadResult(applied, failed);
    }

    private static List<UUID> kings(ConfigValue value) {
        if (!(value instanceof ConfigList list)) throw new IllegalArgumentException("kings: expected a list");
        var kings = new ArrayList<UUID>();
        for (ConfigValue king : list) {
            if (!(king.unwrapped() instanceof String text)) {
                throw new IllegalArgumentException("kings: expected player UUIDs");
            }
            kings.add(UUID.fromString(text));
        }
        return kings;
    }

    /** Reads every trade definition file and stores each valid one by its ID. */
    public ReloadResult reloadTrades(Path directory, String format) throws IOException, SQLException {
        var applied = new ArrayList<Integer>();
        var failed = new ArrayList<Failure>();
        for (Path file : files(directory, format)) {
            try {
                if (format.equals("csv")) throw new IllegalArgumentException("CSV is not supported for trade files");
                var trade = reader.readTrade(file,
                        NpcDefinitionReader.Format.valueOf(format.toUpperCase(Locale.ROOT)));
                int id = tradeIds.resolve(identity("trade-file", file), trade.id());
                repository.saveTrade(id, trade.definition());
                applied.add(id);
            } catch (IOException | RuntimeException | SQLException e) {
                failed.add(new Failure(file.getFileName().toString(), e.getMessage()));
            }
        }
        repository.saveIdentities(tradeIds.assignments());
        return new ReloadResult(applied, failed);
    }

    private static String identity(String kind, Path file) {
        return kind + ":" + file.getFileName().toString().replaceAll("\\.[^.]+$", "");
    }

    private static List<Path> files(Path directory, String format) throws IOException {
        Files.createDirectories(directory);
        try (var stream = Files.list(directory)) {
            return stream.filter(Files::isRegularFile).filter(file -> matches(file, format)).sorted().toList();
        }
    }

    // shortcut: the file extension convention is provisional; revisit with the server file layout.
    private static boolean matches(Path file, String format) {
        String name = file.getFileName().toString();
        if (name.startsWith("_")) return false; // templates and notes
        return switch (format) {
            case "hocon" -> name.endsWith(".conf") || name.endsWith(".hocon");
            case "json" -> name.endsWith(".json");
            case "csv" -> name.endsWith(".csv");
            case "yaml" -> name.endsWith(".yml") || name.endsWith(".yaml");
            default -> throw new IllegalArgumentException("Unknown NPC format " + format);
        };
    }

    private NpcFileDefinition read(Path file, String format) throws IOException {
        if (format.equals("csv")) return csvReader.read(file);
        return reader.read(file, NpcDefinitionReader.Format.valueOf(format.toUpperCase(Locale.ROOT)));
    }

    // shortcut: an inline trade is identified by NPC name and slot; revisit if trades are renamed or moved.
    // A reference to an existing trade is not owned here, so it does not take an identity.
    private NpcFileDefinition resolve(NpcFileDefinition npc) {
        int npcId = npcIds.resolve("npc:" + npc.name(), npc.id());
        var offers = npc.offers().stream().map(offer -> new Offer(
                offer.definition() == null && offer.tradeId() != null
                        ? offer.tradeId()
                        : tradeIds.resolve("trade:" + npc.name() + ":" + offer.slot(), offer.tradeId()),
                offer.slot(), offer.viewItemId(), offer.viewName(), offer.definition())).toList();
        return new NpcFileDefinition(npcId, npc.name(), npc.type(), npc.skin(), npc.level(), npc.profession(), offers,
                npc.option());
    }
}
