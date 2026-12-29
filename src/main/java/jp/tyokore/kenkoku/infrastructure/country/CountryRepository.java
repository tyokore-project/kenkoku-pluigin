package jp.tyokore.kenkoku.infrastructure.country;

import jp.tyokore.kenkoku.infrastructure.treasury.TreasurySchema;
import jp.tyokore.kenkoku.infrastructure.treasury.CoinRegistry;
import jp.tyokore.kenkoku.infrastructure.territory.TerritoryRepository;
import java.sql.Connection;
import jp.tyokore.kenkoku.infrastructure.point.PointSchema;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/** Countries with their integer ID, name and possibly several kings. */
public final class CountryRepository {
    public record Country(int id, String name, List<UUID> kings) {
        public Country {
            if (id <= 0) throw new IllegalArgumentException("Country ID must be positive");
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Country name is required");
            kings = List.copyOf(kings);
            var unique = new LinkedHashSet<UUID>();
            for (UUID king : kings) {
                if (king == null || !unique.add(king)) {
                    throw new IllegalArgumentException("Kings must be distinct players");
                }
            }
        }
    }

    public record CountryName(int id, String name) {}

    private static final String ACTIVE_COUNTRIES = "SELECT id, name FROM countries WHERE deleted = 0 ORDER BY id";
    private final JdbcStore store;

    public CountryRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            TreasurySchema.create(connection);
            CountrySchema.create(connection);
            CountrySchema.createHistory(connection);
            return null;
        });
    }

    public void addKing(int countryId, UUID player, boolean grantRole) throws SQLException {
        store.transaction(connection -> {
            var country = find(countryId).orElseThrow(() -> new IllegalArgumentException("国が存在しません。"));
            if (country.kings().contains(player)) throw new IllegalArgumentException("既に国王です。");
            try (var insert = connection.prepareStatement(
                    "INSERT INTO country_kings (country_id, player_uuid) VALUES (?, ?)")) {
                insert.setInt(1, countryId);
                insert.setString(2, player.toString());
                insert.executeUpdate();
            }
            var membership = NationalityRepository.countryOf(connection, player);
            if (membership.isEmpty()) {
                try (var join = connection.prepareStatement(
                        "INSERT INTO nationalities (player_uuid, country_id) VALUES (?, ?)")) {
                    join.setString(1, player.toString());
                    join.setInt(2, countryId);
                    join.executeUpdate();
                }
            } else if (membership.getAsInt() != countryId) {
                String name = find(membership.getAsInt()).map(Country::name).orElse("不明");
                throw new IllegalArgumentException("既に別の国に所属しています（" + name + "）。先に所属を解除してください。");
            }
            if (grantRole) {
                try (var grant = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                        "INSERT INTO player_roles (player_uuid, role_id) VALUES (?, 'king')"))) {
                    grant.setString(1, player.toString());
                    grant.executeUpdate();
                }
            }
            return null;
        });
    }

    public void removeKing(int countryId, UUID player) throws SQLException {
        store.transaction(connection -> {
            try (var remove = connection.prepareStatement(
                    "DELETE FROM country_kings WHERE country_id = ? AND player_uuid = ?")) {
                remove.setInt(1, countryId);
                remove.setString(2, player.toString());
                if (remove.executeUpdate() == 0) throw new IllegalArgumentException("国王ではありません。");
            }
            // The role is global, so keep it while the player rules another active country.
            try (var revoke = connection.prepareStatement("""
                    DELETE FROM player_roles WHERE player_uuid = ? AND role_id = 'king'
                    AND NOT EXISTS (SELECT 1 FROM country_kings k JOIN countries c ON c.id = k.country_id
                                    WHERE k.player_uuid = ? AND c.deleted = 0)
                    """)) {
                revoke.setString(1, player.toString());
                revoke.setString(2, player.toString());
                revoke.executeUpdate();
            }
            return null;
        });
    }

    public void create(int id, String name) throws SQLException {
        var country = new Country(id, name, List.of());
        store.transaction(connection -> {
            validateIdentity(connection, country, true);
            // A plain insert also rejects a concurrent creation without replacing the winner.
            try (var insert = connection.prepareStatement("INSERT INTO countries (id, name) VALUES (?, ?)")) {
                insert.setInt(1, id);
                insert.setString(2, name);
                insert.executeUpdate();
            }
            return null;
        });
    }

    /** Saves one country and replaces its king list. */
    public void save(Country country) throws SQLException {
        Objects.requireNonNull(country);
        store.transaction(connection -> {
            validateIdentity(connection, country, false);
            try (var statement = connection.prepareStatement(
                    "INSERT INTO countries (id, name) VALUES (?, ?)"
                            + store.dialect().upsert("id", "name = excluded.name"))) {
                statement.setInt(1, country.id());
                statement.setString(2, country.name());
                statement.executeUpdate();
            }
            try (var statement = connection.prepareStatement("DELETE FROM country_kings WHERE country_id = ?")) {
                statement.setInt(1, country.id());
                statement.executeUpdate();
            }
            try (var statement = connection.prepareStatement(
                    "INSERT INTO country_kings (country_id, player_uuid) VALUES (?, ?)")) {
                for (UUID king : country.kings()) {
                    statement.setInt(1, country.id());
                    statement.setString(2, king.toString());
                    statement.addBatch();
                }
                statement.executeBatch();
            }
            return null;
        });
    }

    /**
     * Names are unique regardless of case and including logically deleted
     * rows, matching the database constraint on every supported dialect.
     */
    private static void validateIdentity(Connection connection, Country country, boolean creating) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT id, name FROM countries");
                var result = statement.executeQuery()) {
            while (result.next()) {
                if (creating && result.getInt(1) == country.id()) {
                    throw new IllegalArgumentException("既に使用されている国IDです: " + country.id());
                }
                if (result.getInt(1) != country.id() && result.getString(2).equalsIgnoreCase(country.name())) {
                    throw new IllegalArgumentException("同じ名前の国が既にあります: " + country.name());
                }
            }
        }
    }

    private void prepareDeletion(Connection connection, int id) throws SQLException {
        CoinRegistry.lockCurrencies(connection);
        PointSchema.lock(connection, store.dialect());
        try (var statement = connection.prepareStatement(
                "SELECT 1 FROM countries WHERE id = ? AND deleted = 0" + store.dialect().forUpdate())) {
            statement.setInt(1, id);
            try (var result = statement.executeQuery()) {
                if (!result.next()) throw new IllegalArgumentException("存在しない国 ID です: " + id);
            }
        }
        TreasurySchema.requireEmpty(connection, Integer.toString(id));
        CoinRegistry.retire(connection, Integer.toString(id));
        TerritoryRepository.releaseAll(connection, id);
    }

    /** Logical deletion: the row and its kings stay, but the country is no longer active. */
    public void delete(int id) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Country ID must be positive");
        store.transaction(connection -> {
            prepareDeletion(connection, id);
            try (var statement = connection.prepareStatement("UPDATE countries SET deleted = 1 WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    /**
     * Logically deletes the country in one transaction: every member gets a
     * history entry and loses the membership before the country is marked
     * deleted. A failure rolls back all of it. Returns the released members.
     */
    public List<UUID> deleteReleasingMembers(int id, long leftAt) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Country ID must be positive");
        return store.transaction(connection -> {
            prepareDeletion(connection, id);
            var members = new ArrayList<UUID>();
            try (var statement = connection.prepareStatement(
                    "SELECT player_uuid FROM nationalities WHERE country_id = ? ORDER BY player_uuid")) {
                statement.setInt(1, id);
                try (var result = statement.executeQuery()) {
                    while (result.next()) members.add(UUID.fromString(result.getString(1)));
                }
            }
            try (var history = connection.prepareStatement(
                    "INSERT INTO nationality_history (player_uuid, country_id, left_at) VALUES (?, ?, ?)")) {
                for (UUID member : members) {
                    history.setString(1, member.toString());
                    history.setInt(2, id);
                    history.setLong(3, leftAt);
                    history.addBatch();
                }
                history.executeBatch();
            }
            try (var statement = connection.prepareStatement("DELETE FROM nationalities WHERE country_id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            try (var statement = connection.prepareStatement("UPDATE countries SET deleted = 1 WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            return members;
        });
    }

    /**
     * Sets the master name of one country without touching its kings or its
     * deletion state. A missing country is created without kings.
     */
    public void saveName(int id, String name) throws SQLException {
        var country = new Country(id, name, List.of());
        store.execute(connection -> {
            int updated;
            try (var statement = connection.prepareStatement("UPDATE countries SET name = ? WHERE id = ?")) {
                statement.setString(1, country.name());
                statement.setInt(2, country.id());
                updated = statement.executeUpdate();
            }
            if (updated == 0) {
                try (var statement = connection.prepareStatement(
                        "INSERT INTO countries (id, name) VALUES (?, ?)")) {
                    statement.setInt(1, country.id());
                    statement.setString(2, country.name());
                    statement.executeUpdate();
                }
            }
            return null;
        });
    }

    public Optional<Country> find(int id) throws SQLException {
        return find(id, false);
    }

    /** Including logically deleted countries, for history and inspection. */
    public Optional<Country> findAny(int id) throws SQLException {
        return find(id, true);
    }

    private Optional<Country> find(int id, boolean includeDeleted) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Country ID must be positive");
        return store.execute(connection -> {
            String name;
            try (var statement = connection.prepareStatement("SELECT name FROM countries WHERE id = ?"
                    + (includeDeleted ? "" : " AND deleted = 0"))) {
                statement.setInt(1, id);
                try (var result = statement.executeQuery()) {
                    if (!result.next()) return Optional.empty();
                    name = result.getString(1);
                }
            }
            return Optional.of(new Country(id, name, kings(connection, id)));
        });
    }

    public List<CountryName> activeNames() throws SQLException {
        return store.execute(connection -> {
            var names = new ArrayList<CountryName>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery(ACTIVE_COUNTRIES)) {
                while (result.next()) names.add(new CountryName(result.getInt(1), result.getString(2)));
            }
            return names;
        });
    }

    public List<Country> all() throws SQLException {
        return store.execute(connection -> {
            var countries = new ArrayList<Country>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery(ACTIVE_COUNTRIES)) {
                while (result.next()) {
                    countries.add(new Country(result.getInt(1), result.getString(2), kings(connection, result.getInt(1))));
                }
            }
            return countries;
        });
    }

    private static List<UUID> kings(Connection connection, int countryId) throws SQLException {
        var kings = new ArrayList<UUID>();
        try (var statement = connection.prepareStatement(
                "SELECT player_uuid FROM country_kings WHERE country_id = ? ORDER BY player_uuid")) {
            statement.setInt(1, countryId);
            try (var result = statement.executeQuery()) {
                while (result.next()) kings.add(UUID.fromString(result.getString(1)));
            }
        }
        return kings;
    }
}
