package jp.tyokore.kenkoku.infrastructure.territory;

import java.sql.Connection;
import jp.tyokore.kenkoku.infrastructure.point.PointSchema;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.TreasuryRepository;

public final class TerritoryRepository implements Territories {
    private static final String AT = "world = ? AND dimension = ? AND chunk_x = ? AND chunk_z = ?";
    private final JdbcStore store;
    private final TreasuryRepository treasury;

    public TerritoryRepository(JdbcStore store) {
        this.store = store;
        this.treasury = new TreasuryRepository(store);
    }

    public static void createSchema(Connection connection) throws SQLException {
        PointSchema.createLock(connection);
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS territories (
                        world VARCHAR(255) NOT NULL, dimension VARCHAR(255) NOT NULL,
                        chunk_x INTEGER NOT NULL, chunk_z INTEGER NOT NULL,
                        country_id INTEGER NOT NULL REFERENCES countries(id),
                        PRIMARY KEY (world, dimension, chunk_x, chunk_z)
                    )
                    """);
            sql.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS territory_guests (
                        country_id INTEGER NOT NULL REFERENCES countries(id),
                        guest_uuid VARCHAR(36) NOT NULL, inviter_uuid VARCHAR(36) NOT NULL,
                        invitation_id VARCHAR(36) NOT NULL, expires_at BIGINT NOT NULL,
                        PRIMARY KEY (country_id, guest_uuid)
                    )
                    """);
        }
    }

    private static void bind(PreparedStatement sql, Plot plot) throws SQLException {
        sql.setString(1, plot.world());
        sql.setString(2, plot.dimension());
        sql.setInt(3, plot.x());
        sql.setInt(4, plot.z());
    }

    @Override
    public Optional<Owner> owner(Plot plot) throws SQLException {
        return store.execute(connection -> {
            try (var sql = connection.prepareStatement(
                    "SELECT c.id, c.name FROM territories t JOIN countries c ON c.id = t.country_id WHERE " + AT)) {
                bind(sql, plot);
                try (var rows = sql.executeQuery()) {
                    return rows.next() ? Optional.of(new Owner(rows.getInt(1), rows.getString(2))) : Optional.empty();
                }
            }
        });
    }

    @Override
    public Owner kingdom(UUID actor) throws SQLException {
        return store.execute(connection -> {
            try (var sql = connection.prepareStatement("""
                    SELECT c.id, c.name FROM countries c JOIN nationalities n ON n.country_id = c.id
                    JOIN country_kings k ON k.country_id = c.id AND k.player_uuid = n.player_uuid
                    WHERE c.deleted = 0 AND n.player_uuid = ?
                    """)) {
                sql.setString(1, actor.toString());
                try (var rows = sql.executeQuery()) {
                    if (!rows.next()) throw new IllegalArgumentException("領土を管理できるのは自国の国王だけです。");
                    return new Owner(rows.getInt(1), rows.getString(2));
                }
            }
        });
    }

    @Override
    public boolean canBuild(UUID actor, Plot plot) throws SQLException {
        return store.execute(connection -> {
            try (var sql = connection.prepareStatement("""
                    SELECT 1 FROM territories t WHERE
                    """ + AT + """
                     AND NOT EXISTS (SELECT 1 FROM nationalities n WHERE n.country_id = t.country_id AND n.player_uuid = ?)
                     AND NOT EXISTS (SELECT 1 FROM territory_guests g WHERE g.country_id = t.country_id
                                     AND g.guest_uuid = ? AND g.expires_at > ?)
                    """)) {
                bind(sql, plot);
                sql.setString(5, actor.toString());
                sql.setString(6, actor.toString());
                sql.setLong(7, System.currentTimeMillis());
                try (var rows = sql.executeQuery()) {
                    return !rows.next();
                }
            }
        });
    }

    @Override
    public long claim(UUID actor, int country, Plot plot, long price) throws SQLException {
        return store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            long after = treasury.payForPlot(connection, actor, country, price);
            try (var sql = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                    "INSERT INTO territories (world, dimension, chunk_x, chunk_z, country_id) VALUES (?, ?, ?, ?, ?)"))) {
                bind(sql, plot);
                sql.setInt(5, country);
                if (sql.executeUpdate() != 1) throw new IllegalArgumentException("このチャンクは取得済みです。");
            }
            updatePoints(connection, plot, country);
            return after;
        });
    }

    @Override
    public void release(UUID actor, int country, Plot plot) throws SQLException {
        store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            treasury.requireKing(connection, actor, country);
            try (var sql = connection.prepareStatement("DELETE FROM territories WHERE " + AT + " AND country_id = ?")) {
                bind(sql, plot);
                sql.setInt(5, country);
                if (sql.executeUpdate() != 1) throw new IllegalArgumentException("自国領だけを放棄できます。");
            }
            updatePoints(connection, plot, null);
            return null;
        });
    }

    private static void updatePoints(Connection connection, Plot plot, Integer country) throws SQLException {
        try (var sql = connection.prepareStatement("""
                UPDATE teleport_points SET country_id = ? WHERE world = ? AND dimension = ?
                AND x >= ? AND x < ? AND z >= ? AND z < ?
                """)) {
            sql.setObject(1, country);
            sql.setString(2, plot.world());
            sql.setString(3, plot.dimension());
            long x = plot.x() * 16L;
            long z = plot.z() * 16L;
            sql.setLong(4, x);
            sql.setLong(5, x + 16);
            sql.setLong(6, z);
            sql.setLong(7, z + 16);
            sql.executeUpdate();
        }
    }

    public static void releaseAll(Connection connection, int country) throws SQLException {
        var plots = new ArrayList<Plot>();
        try (var sql = connection.prepareStatement(
                "SELECT world, dimension, chunk_x, chunk_z FROM territories WHERE country_id = ?")) {
            sql.setInt(1, country);
            try (var rows = sql.executeQuery()) {
                while (rows.next()) plots.add(new Plot(rows.getString(1), rows.getString(2), rows.getInt(3), rows.getInt(4)));
            }
        }
        for (var plot : plots) updatePoints(connection, plot, null);
        try (var tables = connection.getMetaData().getTables(connection.getCatalog(), null, "teleport_points", null)) {
            if (tables.next()) clearCountry(connection, country);
        }
        for (String table : java.util.List.of("territories", "territory_guests")) {
            try (var sql = connection.prepareStatement("DELETE FROM " + table + " WHERE country_id = ?")) {
                sql.setInt(1, country);
                sql.executeUpdate();
            }
        }
    }

    private static void clearCountry(Connection connection, int country) throws SQLException {
        try (var sql = connection.prepareStatement("UPDATE teleport_points SET country_id = NULL WHERE country_id = ?")) {
            sql.setInt(1, country);
            sql.executeUpdate();
        }
    }
}
