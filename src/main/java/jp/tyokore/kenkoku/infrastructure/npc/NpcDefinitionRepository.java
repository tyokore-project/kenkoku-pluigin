package jp.tyokore.kenkoku.infrastructure.npc;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition.Offer;
import jp.tyokore.kenkoku.domain.trade.TradeFileDefinition;
import jp.tyokore.kenkoku.domain.trade.TradeTerms;
import jp.tyokore.kenkoku.domain.trade.TradeTerms.ItemAmount;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.storage.SqlDialect;

public final class NpcDefinitionRepository {
    private final JdbcStore store;

    public NpcDefinitionRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            NpcDefinitionSchema.create(connection, store.dialect());
            return null;
        });
    }

    /**
     * Saves one NPC with its offers and any inline trade definitions.
     * IDs must already be resolved; a referenced trade must exist.
     */
    public void save(NpcFileDefinition npc) throws SQLException {
        requireResolved(npc);
        store.transaction(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO npcs (id, name, type, skin, level, profession, point_radius, distance_pricing, base_fee, per_block, rank_step) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                bindNpc(statement, npc);
                statement.executeUpdate();
            }
            for (Offer offer : npc.offers()) {
                if (offer.definition() != null) saveTrade(connection, offer.tradeId(), offer.definition());
                insertOffer(connection, npc.id(), offer);
            }
            return null;
        });
    }

    /**
     * Replaces one NPC's row and offers atomically. Other NPCs, trades no longer
     * referenced, balances and quest counts are left untouched. An inline trade
     * that already exists is overwritten; conflicts are reported by
     * DefinitionReferenceValidator before this is called.
     */
    public void replace(NpcFileDefinition npc) throws SQLException {
        requireResolved(npc);
        store.transaction(connection -> {
            // Update first: an upsert on the ID would abort when the unique name conflicts with the same row.
            int updated;
            try (var statement = connection.prepareStatement(
                    "UPDATE npcs SET name = ?, type = ?, skin = ?, level = ?, profession = ?, point_radius = ?, distance_pricing = ?, base_fee = ?, per_block = ?, rank_step = ? WHERE id = ?")) {
                statement.setString(1, npc.name());
                statement.setString(2, npc.type().name());
                statement.setString(3, npc.skin());
                statement.setInt(4, npc.level());
                statement.setString(5, npc.profession());
                bindOption(statement, npc.option(), 6);
                statement.setInt(11, npc.id());
                updated = statement.executeUpdate();
            }
            if (updated == 0) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO npcs (id, name, type, skin, level, profession, point_radius, distance_pricing, base_fee, per_block, rank_step) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    bindNpc(statement, npc);
                    statement.executeUpdate();
                }
            }
            try (var statement = connection.prepareStatement("DELETE FROM npc_offers WHERE npc_id = ?")) {
                statement.setInt(1, npc.id());
                statement.executeUpdate();
            }
            for (Offer offer : npc.offers()) {
                if (offer.definition() != null) upsertTrade(connection, store.dialect(), offer.tradeId(), offer.definition());
                insertOffer(connection, npc.id(), offer);
            }
            return null;
        });
    }

    private static void requireResolved(NpcFileDefinition npc) {
        Objects.requireNonNull(npc);
        if (npc.id() == null) throw new IllegalArgumentException("NPC definition requires an assigned ID");
        for (Offer offer : npc.offers()) {
            if (offer.tradeId() == null) throw new IllegalArgumentException("Trade IDs must be resolved before saving");
        }
    }

    private static void bindNpc(java.sql.PreparedStatement statement, NpcFileDefinition npc) throws SQLException {
        statement.setInt(1, npc.id());
        statement.setString(2, npc.name());
        statement.setString(3, npc.type().name());
        statement.setString(4, npc.skin());
        statement.setInt(5, npc.level());
        statement.setString(6, npc.profession());
        bindOption(statement, npc.option(), 7);
    }

    private static void bindOption(java.sql.PreparedStatement statement, NpcFileDefinition.Option option, int first)
            throws SQLException {
        if (option.pointRadius() == null) statement.setNull(first, java.sql.Types.DOUBLE);
        else statement.setDouble(first, option.pointRadius());
        if (option.distancePricing() == null) statement.setNull(first + 1, java.sql.Types.INTEGER);
        else statement.setInt(first + 1, option.distancePricing() ? 1 : 0);
        if (option.baseFee() == null) statement.setNull(first + 2, java.sql.Types.BIGINT);
        else statement.setLong(first + 2, option.baseFee());
        if (option.perBlock() == null) statement.setNull(first + 3, java.sql.Types.DOUBLE);
        else statement.setDouble(first + 3, option.perBlock());
        if (option.rankStep() == null) statement.setNull(first + 4, java.sql.Types.BIGINT);
        else statement.setLong(first + 4, option.rankStep());
    }

    private static void insertOffer(Connection connection, int npcId, Offer offer) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO npc_offers (npc_id, slot, trade_id, view_item_id, view_name, inline) VALUES (?, ?, ?, ?, ?, ?)")) {
            statement.setInt(1, npcId);
            statement.setInt(2, offer.slot());
            statement.setInt(3, offer.tradeId());
            statement.setString(4, offer.viewItemId());
            statement.setString(5, offer.viewName());
            statement.setInt(6, offer.definition() != null ? 1 : 0);
            statement.executeUpdate();
        }
    }

    public Optional<NpcFileDefinition> npc(int id) throws SQLException {
        return npc(id, false);
    }

    /** Display only: resolve shared trades too, without changing the editable inline/reference distinction. */
    public Optional<NpcFileDefinition> npcForDisplay(int id) throws SQLException {
        return npc(id, true);
    }

    private Optional<NpcFileDefinition> npc(int id, boolean resolveReferences) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        return store.execute(connection -> {
            String name;
            NpcFileDefinition.Type type;
            String skin;
            int level;
            String profession;
            Double pointRadius;
            Integer distancePricing;
            Long baseFee;
            Double perBlock;
            Long rankStep;
            try (var statement = connection.prepareStatement(
                    "SELECT name, type, skin, level, profession, point_radius, distance_pricing, base_fee, per_block, rank_step FROM npcs WHERE id = ?")) {
                statement.setInt(1, id);
                try (var result = statement.executeQuery()) {
                    if (!result.next()) return Optional.empty();
                    name = result.getString(1);
                    type = NpcFileDefinition.Type.valueOf(result.getString(2));
                    skin = result.getString(3);
                    level = result.getInt(4);
                    profession = result.getString(5);
                    pointRadius = result.getObject(6) == null ? null : result.getDouble(6);
                    distancePricing = result.getObject(7) == null ? null : result.getInt(7);
                    baseFee = result.getObject(8) == null ? null : result.getLong(8);
                    perBlock = result.getObject(9) == null ? null : result.getDouble(9);
                    rankStep = result.getObject(10) == null ? null : result.getLong(10);
                }
            }
            var offers = new ArrayList<Offer>();
            Map<Integer, List<ItemAmount>> costs = null;
            Map<Integer, List<ItemAmount>> rewards = null;
            try (var statement = connection.prepareStatement(
                    "SELECT o.slot, o.trade_id, o.view_item_id, o.view_name, o.inline, t.title, t.type, "
                            + "t.currency_cost, t.currency_reward, t.completion_limit FROM npc_offers o "
                            + "LEFT JOIN trades t ON t.id = o.trade_id WHERE o.npc_id = ? ORDER BY o.slot")) {
                statement.setInt(1, id);
                try (var result = statement.executeQuery()) {
                    while (result.next()) {
                        int tradeId = result.getInt(2);
                        TradeFileDefinition trade = null;
                        if ((resolveReferences || result.getInt(5) == 1) && result.getString(6) != null) {
                            if (costs == null) {
                                costs = offerItems(connection, "trade_cost_items", id, resolveReferences);
                                rewards = offerItems(connection, "trade_reward_items", id, resolveReferences);
                            }
                            trade = new TradeFileDefinition(result.getString(6),
                                    TradeFileDefinition.Type.valueOf(result.getString(7)),
                                    new TradeTerms(result.getLong(8), costs.getOrDefault(tradeId, List.of())),
                                    result.getLong(9), rewards.getOrDefault(tradeId, List.of()),
                                    result.getObject(10) == null ? null : result.getInt(10));
                        }
                        offers.add(new Offer(tradeId, result.getInt(1), result.getString(3), result.getString(4), trade));
                    }
                }
            }
            return Optional.of(new NpcFileDefinition(id, name, type, skin, level, profession, offers,
                    new NpcFileDefinition.Option(pointRadius,
                            distancePricing == null ? null : distancePricing != 0, baseFee, perBlock, rankStep)));
        });
    }

    private static Map<Integer, List<ItemAmount>> offerItems(Connection connection, String table, int npcId, boolean resolveReferences)
            throws SQLException {
        var items = new LinkedHashMap<Integer, List<ItemAmount>>();
        try (var statement = connection.prepareStatement(
                "SELECT trade_id, item_key, amount FROM " + table
                        + " WHERE trade_id IN (SELECT trade_id FROM npc_offers WHERE npc_id = ?"
                        + (resolveReferences ? "" : " AND inline = 1") + ") ORDER BY trade_id, position")) {
            statement.setInt(1, npcId);
            try (var result = statement.executeQuery()) {
                while (result.next()) {
                    items.computeIfAbsent(result.getInt(1), ignored -> new ArrayList<>())
                            .add(new ItemAmount(result.getString(2), result.getInt(3)));
                }
            }
        }
        return items;
    }

    /** Saves or updates one trade definition by ID. */
    public void saveTrade(int id, TradeFileDefinition trade) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Trade ID must be positive");
        Objects.requireNonNull(trade);
        store.transaction(connection -> {
            upsertTrade(connection, store.dialect(), id, trade);
            return null;
        });
    }

    public Optional<TradeFileDefinition> trade(int id) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Trade ID must be positive");
        return store.execute(connection -> Optional.ofNullable(trade(connection, id)));
    }

    /** Every stored NPC ID, for seeding {@link DefinitionIdAllocator}. */
    public List<Integer> npcIds() throws SQLException {
        return ids("SELECT id FROM npcs ORDER BY id");
    }

    /** Every stored trade ID, for seeding {@link DefinitionIdAllocator}. */
    public List<Integer> tradeIds() throws SQLException {
        return ids("SELECT id FROM trades ORDER BY id");
    }

    private List<Integer> ids(String sql) throws SQLException {
        return store.execute(connection -> {
            var ids = new ArrayList<Integer>();
            try (var statement = connection.createStatement(); var result = statement.executeQuery(sql)) {
                while (result.next()) ids.add(result.getInt(1));
            }
            return ids;
        });
    }

    /** Identity to ID assignments saved from earlier reloads. */
    public Map<String, Integer> identities() throws SQLException {
        return store.execute(connection -> {
            var assignments = new LinkedHashMap<String, Integer>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery("SELECT identity, definition_id FROM definition_ids")) {
                while (result.next()) assignments.put(result.getString(1), result.getInt(2));
            }
            return assignments;
        });
    }

    public void saveIdentities(Map<String, Integer> assignments) throws SQLException {
        Objects.requireNonNull(assignments);
        store.transaction(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO definition_ids (identity, definition_id) VALUES (?, ?)"
                            + store.dialect().upsert("identity", "definition_id = excluded.definition_id"))) {
                for (var entry : assignments.entrySet()) {
                    statement.setString(1, entry.getKey());
                    statement.setInt(2, entry.getValue());
                    statement.addBatch();
                }
                statement.executeBatch();
            }
            return null;
        });
    }

    private static void saveTrade(Connection connection, int id, TradeFileDefinition trade) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO trades (id, title, type, currency_cost, currency_reward, completion_limit) VALUES (?, ?, ?, ?, ?, ?)")) {
            statement.setInt(1, id);
            statement.setString(2, trade.title());
            statement.setString(3, trade.type().name());
            statement.setLong(4, trade.costs().currencyCost());
            statement.setLong(5, trade.currencyReward());
            statement.setObject(6, trade.limit());
            statement.executeUpdate();
        }
        saveItems(connection, "trade_cost_items", id, trade.costs().items());
        saveItems(connection, "trade_reward_items", id, trade.itemRewards());
    }

    private static void upsertTrade(Connection connection, SqlDialect dialect, int id, TradeFileDefinition trade)
            throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO trades (id, title, type, currency_cost, currency_reward, completion_limit) "
                        + "VALUES (?, ?, ?, ?, ?, ?)"
                        + dialect.upsert("id", "title = excluded.title, type = excluded.type, "
                        + "currency_cost = excluded.currency_cost, currency_reward = excluded.currency_reward, "
                        + "completion_limit = excluded.completion_limit"))) {
            statement.setInt(1, id);
            statement.setString(2, trade.title());
            statement.setString(3, trade.type().name());
            statement.setLong(4, trade.costs().currencyCost());
            statement.setLong(5, trade.currencyReward());
            statement.setObject(6, trade.limit());
            statement.executeUpdate();
        }
        for (String table : List.of("trade_cost_items", "trade_reward_items")) {
            try (var statement = connection.prepareStatement("DELETE FROM " + table + " WHERE trade_id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
        }
        saveItems(connection, "trade_cost_items", id, trade.costs().items());
        saveItems(connection, "trade_reward_items", id, trade.itemRewards());
    }

    private static void saveItems(Connection connection, String table, int tradeId, List<ItemAmount> items)
            throws SQLException {
        for (int position = 0; position < items.size(); position++) {
            var item = items.get(position);
            try (var statement = connection.prepareStatement(
                    "INSERT INTO " + table + " (trade_id, position, item_key, amount) VALUES (?, ?, ?, ?)")) {
                statement.setInt(1, tradeId);
                statement.setInt(2, position);
                statement.setString(3, item.key());
                statement.setInt(4, item.amount());
                statement.executeUpdate();
            }
        }
    }

    private static TradeFileDefinition trade(Connection connection, int id) throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT title, type, currency_cost, currency_reward, completion_limit FROM trades WHERE id = ?")) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                if (!result.next()) return null;
                int limit = result.getInt(5);
                Integer completionLimit = result.wasNull() ? null : limit;
                return new TradeFileDefinition(result.getString(1),
                        TradeFileDefinition.Type.valueOf(result.getString(2)),
                        new TradeTerms(result.getLong(3), items(connection, "trade_cost_items", id)),
                        result.getLong(4), items(connection, "trade_reward_items", id),
                        completionLimit);
            }
        }
    }

    private static List<ItemAmount> items(Connection connection, String table, int tradeId) throws SQLException {
        var items = new ArrayList<ItemAmount>();
        try (var statement = connection.prepareStatement(
                "SELECT item_key, amount FROM " + table + " WHERE trade_id = ? ORDER BY position")) {
            statement.setInt(1, tradeId);
            try (var result = statement.executeQuery()) {
                while (result.next()) items.add(new ItemAmount(result.getString(1), result.getInt(2)));
            }
        }
        return items;
    }
}
