package jp.tyokore.kenkoku.infrastructure.npc;

import java.sql.Connection;
import java.sql.SQLException;

final class NpcDefinitionSchema {
    private NpcDefinitionSchema() {}

    static void create(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS npcs (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    name TEXT NOT NULL UNIQUE,
                    type TEXT NOT NULL,
                    skin TEXT,
                    level INTEGER NOT NULL CHECK(level BETWEEN 1 AND 5),
                    profession TEXT
                ) STRICT
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS trades (
                    id INTEGER PRIMARY KEY CHECK(id > 0),
                    title TEXT NOT NULL,
                    type TEXT NOT NULL,
                    currency_cost INTEGER NOT NULL CHECK(currency_cost >= 0),
                    currency_reward INTEGER NOT NULL CHECK(currency_reward >= 0),
                    completion_limit INTEGER CHECK(completion_limit > 0)
                ) STRICT
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS trade_cost_items (
                    trade_id INTEGER NOT NULL REFERENCES trades(id) ON DELETE CASCADE,
                    position INTEGER NOT NULL CHECK(position >= 0),
                    item_key TEXT NOT NULL,
                    amount INTEGER NOT NULL CHECK(amount > 0),
                    PRIMARY KEY (trade_id, position)
                ) STRICT
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS trade_reward_items (
                    trade_id INTEGER NOT NULL REFERENCES trades(id) ON DELETE CASCADE,
                    position INTEGER NOT NULL CHECK(position >= 0),
                    item_key TEXT NOT NULL,
                    amount INTEGER NOT NULL CHECK(amount > 0),
                    PRIMARY KEY (trade_id, position)
                ) STRICT
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS npc_offers (
                    npc_id INTEGER NOT NULL REFERENCES npcs(id) ON DELETE CASCADE,
                    slot INTEGER NOT NULL CHECK(slot >= 0),
                    trade_id INTEGER NOT NULL REFERENCES trades(id),
                    view_item_id TEXT NOT NULL,
                    inline INTEGER NOT NULL CHECK(inline IN (0, 1)),
                    PRIMARY KEY (npc_id, slot)
                ) STRICT
                """);
            statement.executeUpdate("""
                CREATE TABLE IF NOT EXISTS definition_ids (
                    identity TEXT PRIMARY KEY,
                    definition_id INTEGER NOT NULL CHECK(definition_id > 0)
                ) STRICT
                """);
        }
    }
}
