package jp.tyokore.kenkoku.infrastructure.npc;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/** Where each placed NPC currently stands, so an update can enumerate its targets. */
public final class NpcPlacementRepository {
    private static final String COLUMNS = "entity_uuid, npc_id, world, x, y, z, yaw, pitch";

    public record Placement(int npcId, UUID entity, String world, double x, double y, double z,
                            float yaw, float pitch) {
        public Placement {
            if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
            Objects.requireNonNull(entity);
            if (world == null || world.isBlank()) throw new IllegalArgumentException("World name is required");
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
                throw new IllegalArgumentException("Placement coordinates must be finite");
            }
        }
    }

    private final JdbcStore store;

    public NpcPlacementRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS npc_placements (
                        entity_uuid VARCHAR(36) PRIMARY KEY,
                        npc_id INTEGER NOT NULL CHECK(npc_id > 0),
                        world VARCHAR(255) NOT NULL,
                        x REAL NOT NULL,
                        y REAL NOT NULL,
                        z REAL NOT NULL,
                        yaw REAL NOT NULL,
                        pitch REAL NOT NULL
                    )
                    """);
            }
            return null;
        });
    }

    public void record(Placement placement) throws SQLException {
        Objects.requireNonNull(placement);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "INSERT INTO npc_placements VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
                            + store.dialect().upsert("entity_uuid", "npc_id = excluded.npc_id, world = excluded.world, "
                            + "x = excluded.x, y = excluded.y, z = excluded.z, yaw = excluded.yaw, pitch = excluded.pitch"))) {
                statement.setString(1, placement.entity().toString());
                statement.setInt(2, placement.npcId());
                statement.setString(3, placement.world());
                statement.setDouble(4, placement.x());
                statement.setDouble(5, placement.y());
                statement.setDouble(6, placement.z());
                statement.setFloat(7, placement.yaw());
                statement.setFloat(8, placement.pitch());
                statement.executeUpdate();
            }
            return null;
        });
    }

    public Optional<Placement> find(UUID entity) throws SQLException {
        Objects.requireNonNull(entity);
        return store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM npc_placements WHERE entity_uuid = ?")) {
                statement.setString(1, entity.toString());
                try (var result = statement.executeQuery()) {
                    return result.next() ? Optional.of(read(result)) : Optional.empty();
                }
            }
        });
    }

    public List<Placement> placements() throws SQLException {
        return store.execute(connection -> {
            var placements = new ArrayList<Placement>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery(
                            "SELECT " + COLUMNS + " FROM npc_placements ORDER BY npc_id")) {
                while (result.next()) placements.add(read(result));
            }
            return placements;
        });
    }

    public void remove(UUID entity) throws SQLException {
        Objects.requireNonNull(entity);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement("DELETE FROM npc_placements WHERE entity_uuid = ?")) {
                statement.setString(1, entity.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static Placement read(ResultSet result) throws SQLException {
        return new Placement(result.getInt(2), UUID.fromString(result.getString(1)), result.getString(3),
                result.getDouble(4), result.getDouble(5), result.getDouble(6),
                (float) result.getDouble(7), (float) result.getDouble(8));
    }
}
