package jp.tyokore.kenkoku.infrastructure.organization;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

public final class CasteRepository {
    public record Caste(int level, String name) {
        public Caste {
            if (name.isBlank() || name.length() > 64 || name.contains("§") || name.chars().anyMatch(Character::isISOControl)) {
                throw new IllegalArgumentException("名称は装飾や制御文字を含めず1〜64文字で指定してください。");
            }
        }
    }

    private record Scope(String id, Integer country) {
        static Scope parse(String value) {
            try {
                if (value.length() == 36) return new Scope(UUID.fromString(value).toString(), null);
                int country = Integer.parseInt(value);
                if (country > 0) return new Scope(Integer.toString(country), country);
            } catch (IllegalArgumentException ignored) {
                // Both forms share the same usage message.
            }
            throw new IllegalArgumentException("国IDまたは独立組織のUUIDを指定してください。");
        }

        void bind(PreparedStatement statement, int index) throws SQLException {
            if (country == null) statement.setString(index, id);
            else statement.setInt(index, country);
        }
    }

    private final JdbcStore store;

    public CasteRepository(JdbcStore store) throws SQLException {
        this.store = store;
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS organization_castes (
                        org_id VARCHAR(36) NOT NULL,
                        caste_level INTEGER NOT NULL,
                        name VARCHAR(64) NOT NULL,
                        PRIMARY KEY (org_id, caste_level)
                    )
                    """);
                for (String table : List.of("nationalities", "independent_roster")) {
                    boolean exists = false;
                    try (var rows = statement.executeQuery("SELECT * FROM " + table + " WHERE 1 = 0")) {
                        var meta = rows.getMetaData();
                        for (int i = 1; i <= meta.getColumnCount(); i++) {
                            if ("caste_level".equalsIgnoreCase(meta.getColumnName(i))) exists = true;
                        }
                    }
                    if (!exists) statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN caste_level INTEGER");
                }
            }
            return null;
        });
    }

    public record Target(String id, String name, boolean manager) {
        public boolean country() { return id.length() != 36; }
    }

    public List<Target> targets(UUID actor) throws SQLException {
        return store.execute(connection -> {
            var result = new ArrayList<Target>();
            for (String sql : List.of("""
                    SELECT c.id, c.name, CASE WHEN m.member_role = 'host' THEN 1 ELSE 0 END
                    FROM country_organization_members m JOIN countries c ON c.id = m.country_id
                    WHERE m.player_uuid = ? AND c.deleted = 0
                    """, """
                    SELECT o.org_id, o.name, r.is_host FROM independent_roster r
                    JOIN independent_organizations o ON o.org_id = r.org_id
                    WHERE r.player_uuid = ? ORDER BY o.name, o.org_id
                    """)) {
                try (var query = connection.prepareStatement(sql)) {
                    query.setString(1, actor.toString());
                    try (var rows = query.executeQuery()) {
                        while (rows.next()) result.add(new Target(rows.getString(1), rows.getString(2), rows.getInt(3) == 1));
                    }
                }
            }
            return result;
        });
    }

    /** For authorized history investigation only. Do not enumerate unrelated memberships on Tab. */
    public List<Target> namedForInvestigation(String name) throws SQLException {
        return store.execute(connection -> {
            var result = new ArrayList<Target>();
            for (String sql : List.of("SELECT id, name FROM countries WHERE name = ?",
                    "SELECT org_id, name FROM independent_organizations WHERE name = ?")) {
                try (var query = connection.prepareStatement(sql)) {
                    query.setString(1, name);
                    try (var rows = query.executeQuery()) {
                        while (rows.next()) result.add(new Target(rows.getString(1), rows.getString(2), false));
                    }
                }
            }
            return result;
        });
    }

    public java.util.Map<UUID, Boolean> roster(String id, UUID actor) throws SQLException {
        Scope scope = Scope.parse(id);
        return store.execute(connection -> {
            authorize(connection, scope, actor, false);
            var members = new java.util.HashMap<UUID, Boolean>();
            String sql = scope.country == null
                    ? "SELECT player_uuid, is_host FROM independent_roster WHERE org_id = ?"
                    : "SELECT player_uuid, 0 FROM nationalities WHERE country_id = ?";
            try (var query = connection.prepareStatement(sql)) {
                scope.bind(query, 1);
                try (var rows = query.executeQuery()) {
                    while (rows.next()) members.put(UUID.fromString(rows.getString(1)), rows.getInt(2) == 1);
                }
            }
            return members;
        });
    }

    public List<String> scopes(UUID actor) throws SQLException {
        return targets(actor).stream().map(Target::id).toList();
    }

    private void authorize(Connection connection, Scope scope, UUID actor, boolean edit) throws SQLException {
        if (edit) {
            String lock = scope.country == null ? "SELECT org_id FROM independent_organizations WHERE org_id = ?"
                    : "SELECT id FROM countries WHERE id = ? AND deleted = 0";
            try (var query = connection.prepareStatement(lock + store.dialect().forUpdate())) {
                scope.bind(query, 1);
                try (var rows = query.executeQuery()) {
                    if (!rows.next()) throw new IllegalArgumentException("組織が見つかりません。");
                }
            }
        }
        String sql = scope.country == null
                ? "SELECT is_host FROM independent_roster WHERE org_id = ? AND player_uuid = ?"
                : "SELECT CASE WHEN member_role = 'host' THEN 1 ELSE 0 END FROM country_organization_members"
                        + " WHERE country_id = ? AND player_uuid = ?";
        try (var query = connection.prepareStatement(sql)) {
            scope.bind(query, 1);
            query.setString(2, actor.toString());
            try (var rows = query.executeQuery()) {
                if (!rows.next() || (edit && rows.getInt(1) != 1)) {
                    throw new IllegalArgumentException("この組織で操作する権限がありません。");
                }
            }
        }
    }

    public void define(String id, UUID actor, Caste caste) throws SQLException {
        Scope scope = Scope.parse(id);
        store.transaction(connection -> {
            authorize(connection, scope, actor, true);
            try (var statement = connection.prepareStatement(
                    "INSERT INTO organization_castes (org_id, caste_level, name) VALUES (?, ?, ?)"
                            + store.dialect().upsert("org_id, caste_level", "name = excluded.name"))) {
                statement.setString(1, scope.id);
                statement.setInt(2, caste.level);
                statement.setString(3, caste.name);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public List<Caste> list(String id, UUID actor) throws SQLException {
        Scope scope = Scope.parse(id);
        return store.execute(connection -> {
            authorize(connection, scope, actor, false);
            var result = new ArrayList<Caste>();
            try (var query = connection.prepareStatement(
                    "SELECT caste_level, name FROM organization_castes WHERE org_id = ? ORDER BY caste_level")) {
                query.setString(1, scope.id);
                try (var rows = query.executeQuery()) {
                    while (rows.next()) result.add(new Caste(rows.getInt(1), rows.getString(2)));
                }
            }
            return result;
        });
    }

    private static Optional<Caste> assigned(Connection connection, Scope scope, UUID target) throws SQLException {
        String sql = scope.country == null
                ? "SELECT caste_level FROM independent_roster WHERE org_id = ? AND player_uuid = ?"
                : "SELECT caste_level FROM nationalities WHERE country_id = ? AND player_uuid = ?";
        try (var query = connection.prepareStatement(
                "SELECT m.caste_level, c.name FROM (" + sql + ") m LEFT JOIN organization_castes c"
                        + " ON c.org_id = ? AND c.caste_level = m.caste_level")) {
            scope.bind(query, 1);
            query.setString(2, target.toString());
            query.setString(3, scope.id);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("対象者は所属していません。");
                if (rows.getString(2) == null) return Optional.empty();
                return Optional.of(new Caste(rows.getInt(1), rows.getString(2)));
            }
        }
    }

    public Optional<Caste> show(String id, UUID actor, UUID target) throws SQLException {
        Scope scope = Scope.parse(id);
        return store.execute(connection -> {
            authorize(connection, scope, actor, false);
            return assigned(connection, scope, target);
        });
    }

    public void assign(String id, UUID actor, UUID target, Integer level) throws SQLException {
        Scope scope = Scope.parse(id);
        store.transaction(connection -> {
            authorize(connection, scope, actor, true);
            if (level != null) {
                try (var query = connection.prepareStatement(
                        "SELECT 1 FROM organization_castes WHERE org_id = ? AND caste_level = ?")) {
                    query.setString(1, scope.id);
                    query.setInt(2, level);
                    try (var rows = query.executeQuery()) {
                        if (!rows.next()) throw new IllegalArgumentException("未定義のカーストです。");
                    }
                }
            }
            String sql = scope.country == null
                    ? "UPDATE independent_roster SET caste_level = ? WHERE org_id = ? AND player_uuid = ?"
                    : "UPDATE nationalities SET caste_level = ? WHERE country_id = ? AND player_uuid = ?";
            try (var update = connection.prepareStatement(sql)) {
                update.setObject(1, level, java.sql.Types.INTEGER);
                scope.bind(update, 2);
                update.setString(3, target.toString());
                if (update.executeUpdate() == 0) assigned(connection, scope, target);
            }
            return null;
        });
    }
}
