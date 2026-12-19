package jp.tyokore.kenkoku.infrastructure.npc;

import com.typesafe.config.ConfigValueFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;

public final class CsvNpcReader {
    static final List<String> HEADER = List.of("kind", "id", "slot", "name", "type", "view_item_id",
            "skin", "level", "profession", "limit", "amount", "view_name");
    private static final List<String> OLD_HEADER = List.of("kind", "id", "slot", "name", "type", "view_item_id",
            "skin", "level", "profession", "limit", "amount");
    private static final CSVFormat FORMAT = CSVFormat.RFC4180.builder().setHeader().get();

    public NpcFileDefinition read(Path file) throws IOException {
        try (var source = Files.newBufferedReader(file); var parser = FORMAT.parse(source)) {
            var header = parser.getHeaderNames();
            // New header only appends view_name at the end (backward compatible), but old readers reject it (forward-incompatible).
            if (!header.equals(HEADER) && !header.equals(OLD_HEADER)) throw new IllegalArgumentException("Unexpected NPC CSV header");
            var records = parser.getRecords().iterator();
            if (!records.hasNext()) throw new IllegalArgumentException("NPC row is required");
            var first = records.next();
            if (!first.isConsistent() || !first.get("kind").equals("npc")) throw invalid(first, "expected an NPC row");
            var npc = fields(first, header, "id", "name", "type", "skin", "level", "profession");
            var trades = new LinkedHashMap<Integer, Trade>();
            while (records.hasNext()) readRow(records.next(), trades, header);
            npc.put("trades", trades.values().stream().map(Trade::finish).toList());
            return NpcDefinitionReader.decode(ConfigValueFactory.fromMap(npc, file.getFileName().toString()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private static void readRow(CSVRecord row, Map<Integer, Trade> trades, List<String> header) {
        if (!row.isConsistent()) throw invalid(row, "wrong column count");
        String kind = row.get("kind");
        switch (kind) {
            case "trade", "reference" -> {
                boolean reference = kind.equals("reference");
                var trade = reference ? fields(row, header, "id", "slot", "view_item_id", "view_name")
                        : fields(row, header, "id", "slot", "name", "type", "view_item_id", "limit", "view_name");
                if (!reference) {
                    trade.put("title", required(row, "name"));
                    trade.put("type", required(row, "type"));
                    trade.remove("name");
                }
                int slot = Integer.parseInt(required(row, "slot"));
                if (trades.putIfAbsent(slot, new Trade(trade, reference)) != null) {
                    throw invalid(row, "duplicate trade slot " + slot);
                }
            }
            case "cost", "reward" -> {
                allow(row, header, Set.of("id", "slot", "amount"));
                int slot = Integer.parseInt(required(row, "slot"));
                var trade = trades.get(slot);
                if (trade == null || trade.reference) throw invalid(row, "expected a preceding full trade at slot " + slot);
                var terms = kind.equals("cost") ? trade.costs : trade.rewards;
                terms.add(row);
            }
            default -> throw invalid(row, "unexpected row kind " + kind);
        }
    }

    private static Map<String, Object> fields(CSVRecord row, List<String> header, String... columns) {
        allow(row, header, Set.of(columns));
        var result = new LinkedHashMap<String, Object>();
        for (String column : columns) {
            if (!row.isMapped(column)) continue;
            String value = row.get(column);
            if (value.isEmpty()) continue;
            switch (column) {
                case "id", "slot", "level", "limit" -> result.put(column, Integer.valueOf(value));
                default -> result.put(column, value);
            }
        }
        return result;
    }

    private static void allow(CSVRecord row, List<String> header, Set<String> columns) {
        for (String name : header) {
            if (!name.equals("kind") && !columns.contains(name) && !row.get(name).isEmpty()) {
                throw invalid(row, "unexpected value in " + name);
            }
        }
    }

    private static String required(CSVRecord row, String column) {
        String value = row.get(column);
        if (value.isEmpty()) throw invalid(row, column + " is required");
        return value;
    }

    private static IllegalArgumentException invalid(CSVRecord row, String message) {
        return new IllegalArgumentException("row " + row.getRecordNumber() + ": " + message);
    }

    private static final class Trade {
        private final Map<String, Object> fields;
        private final boolean reference;
        private final Terms costs = new Terms();
        private final Terms rewards = new Terms();

        Trade(Map<String, Object> fields, boolean reference) {
            this.fields = fields;
            this.reference = reference;
        }

        Map<String, Object> finish() {
            if (!reference) {
                fields.put("costs", costs.fields());
                fields.put("rewards", rewards.fields());
            }
            return fields;
        }
    }

    private static final class Terms {
        private final List<Map<String, Object>> items = new ArrayList<>();
        private Long currency;

        void add(CSVRecord row) {
            String id = row.get("id");
            String amount = required(row, "amount");
            if (id.isEmpty()) {
                if (currency != null) throw invalid(row, "duplicate currency row");
                currency = Long.valueOf(amount);
            } else {
                items.add(Map.of("id", id, "amount", Integer.valueOf(amount)));
            }
        }

        Map<String, Object> fields() {
            return Map.of("currency", currency == null ? 0L : currency, "items", items);
        }
    }
}
