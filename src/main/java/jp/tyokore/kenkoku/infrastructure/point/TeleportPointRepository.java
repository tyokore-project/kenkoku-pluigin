package jp.tyokore.kenkoku.infrastructure.point;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/** Teleport points stored by integer ID with a unique name. */
public final class TeleportPointRepository {
    public record StoredPoint(int id, TeleportPoint point) {
        public StoredPoint {
            if (id <= 0) throw new IllegalArgumentException("Point ID must be positive");
            Objects.requireNonNull(point);
        }
    }

    static final String COLUMNS = "id, name, world, dimension, x, y, z, yaw, pitch, country_id, fee";

    private final JdbcStore store;

    public TeleportPointRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            PointSchema.create(connection, store.dialect());
            return null;
        });
    }

    public void save(int id, TeleportPoint point) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Point ID must be positive");
        Objects.requireNonNull(point);
        store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            write(connection, id, point, null, true);
            return null;
        });
    }

    void write(java.sql.Connection connection, int id, TeleportPoint point, java.util.UUID owner, boolean update) throws SQLException {
        try (var statement = connection.prepareStatement(
                "INSERT INTO teleport_points (" + COLUMNS + ", owner_uuid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                        + (update ? store.dialect().upsert("id", "name = excluded.name, world = excluded.world, "
                        + "dimension = excluded.dimension, x = excluded.x, y = excluded.y, z = excluded.z, "
                        + "yaw = excluded.yaw, pitch = excluded.pitch, country_id = excluded.country_id, "
                        + "fee = excluded.fee") : ""))) {
            statement.setInt(1, id);
            statement.setString(2, point.name());
            statement.setString(3, point.world());
            statement.setString(4, point.dimension());
            statement.setDouble(5, point.x());
            statement.setDouble(6, point.y());
            statement.setDouble(7, point.z());
            statement.setFloat(8, point.yaw());
            statement.setFloat(9, point.pitch());
            statement.setObject(10, point.countryId());
            statement.setLong(11, point.fee());
            statement.setString(12, owner == null ? null : owner.toString());
            statement.executeUpdate();
        }
    }

    public Optional<StoredPoint> find(int id) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Point ID must be positive");
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM teleport_points WHERE id = ?")) {
                statement.setInt(1, id);
                return read(statement.executeQuery());
            }
        });
    }

    public Optional<StoredPoint> find(String name) throws SQLException {
        Objects.requireNonNull(name);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM teleport_points WHERE name = ?")) {
                statement.setString(1, name);
                return read(statement.executeQuery());
            }
        });
    }

    public List<StoredPoint> all() throws SQLException {
        return store.execute(connection -> {
            var points = new ArrayList<StoredPoint>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery("SELECT " + COLUMNS + " FROM teleport_points ORDER BY id")) {
                while (result.next()) points.add(entry(result));
            }
            return points;
        });
    }

    public void delete(int id) throws SQLException {
        if (id <= 0) throw new IllegalArgumentException("Point ID must be positive");
        store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            try (var statement = connection.prepareStatement("DELETE FROM teleport_points WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public void create(TeleportPoint point) throws SQLException {
        store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            write(connection, nextId(), point, null, false);
            return null;
        });
    }

    public int nextId() throws SQLException {
        return store.execute(connection -> {
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery("SELECT COALESCE(MAX(id), 0) + 1 FROM teleport_points")) {
                return result.next() ? result.getInt(1) : 1;
            }
        });
    }

    private static Optional<StoredPoint> read(java.sql.ResultSet result) throws SQLException {
        return result.next() ? Optional.of(entry(result)) : Optional.empty();
    }

    static StoredPoint entry(java.sql.ResultSet result) throws SQLException {
        int country = result.getInt(10);
        Integer countryId = result.wasNull() ? null : country;
        return new StoredPoint(result.getInt(1), new TeleportPoint(result.getString(2), result.getString(3),
                result.getString(4), result.getDouble(5), result.getDouble(6), result.getDouble(7),
                (float) result.getDouble(8), (float) result.getDouble(9), countryId, result.getLong(11)));
    }
}
