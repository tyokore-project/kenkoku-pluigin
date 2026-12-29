package jp.tyokore.kenkoku.infrastructure.point;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.point.PointPolicy;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

public final class PlayerPointRepository implements PlayerPoints {
    private final JdbcStore store;
    private final TeleportPointRepository points;
    private final long price;
    private final int limit;

    public PlayerPointRepository(JdbcStore store, TeleportPointRepository points, long price, int limit) {
        if (price < 0 || limit < 0) throw new IllegalArgumentException("Invalid registration settings");
        this.store = store;
        this.points = points;
        this.price = price;
        this.limit = limit;
    }

    @Override
    public List<StoredPoint> owned(UUID actor) throws SQLException {
        return store.execute(connection -> {
            var result = new ArrayList<StoredPoint>();
            try (var sql = connection.prepareStatement("SELECT " + TeleportPointRepository.COLUMNS
                    + " FROM teleport_points WHERE owner_uuid = ? ORDER BY id")) {
                sql.setString(1, actor.toString());
                try (var rows = sql.executeQuery()) {
                    while (rows.next()) result.add(TeleportPointRepository.entry(rows));
                }
            }
            return result;
        });
    }

    @Override
    public Result register(UUID actor, TeleportPoint point) throws SQLException {
        return change(actor, null, point, point.name(), 0);
    }

    @Override
    public Result move(UUID actor, StoredPoint target, TeleportPoint location) throws SQLException {
        return change(actor, target, location, target.point().name(), target.point().fee());
    }

    @Override
    public Result rename(UUID actor, StoredPoint target, String name) throws SQLException {
        if (name == null) return Result.INVALID;
        return change(actor, target, null, name, target.point().fee());
    }

    @Override
    public Result fee(UUID actor, StoredPoint target, long amount) throws SQLException {
        if (amount < 0 || amount > 1_000_000) return Result.INVALID;
        return change(actor, target, null, target.point().name(), amount);
    }

    @Override
    public Result delete(UUID actor, StoredPoint target) throws SQLException {
        return change(actor, java.util.Objects.requireNonNull(target), null, null, 0);
    }

    private Result change(UUID actor, StoredPoint target, TeleportPoint location, String name, long fee)
            throws SQLException {
        if (name != null && (name.isBlank() || name.length() > 255 || !name.equals(name.strip())
                || name.contains("§") || name.contains("」") || name.codePoints().anyMatch(Character::isISOControl))) return Result.INVALID;
        return store.transaction(connection -> {
            PointSchema.lock(connection, store.dialect());
            int max = 0;
            int count = 0;
            boolean authorized = target == null;
            Result conflict = null;
            try (var sql = connection.createStatement();
                 var rows = sql.executeQuery("SELECT " + TeleportPointRepository.COLUMNS + ", owner_uuid FROM teleport_points")) {
                while (rows.next()) {
                    var current = TeleportPointRepository.entry(rows);
                    max = Math.max(max, current.id());
                    String owner = rows.getString(12);
                    boolean mine = PointPolicy.owns(actor, owner == null ? null : UUID.fromString(owner));
                    if (mine) count++;
                    if (target != null && target.id() == current.id()) {
                        authorized = mine && target.equals(current);
                        continue;
                    }
                    if (current.point().name().equalsIgnoreCase(name)) conflict = Result.DUPLICATE;
                    if (location != null && PointPolicy.tooClose(location, current.point()) && conflict == null)
                        conflict = Result.TOO_CLOSE;
                }
            }
            if (!authorized) return Result.DENIED;
            if (conflict != null) return conflict;
            if (target == null && (count >= limit || max == Integer.MAX_VALUE)) return Result.LIMIT;
            int id = target == null ? max + 1 : target.id();
            if (name == null) {
                try (var sql = connection.prepareStatement("DELETE FROM teleport_points WHERE id = ?")) {
                    sql.setInt(1, id);
                    sql.executeUpdate();
                }
                return Result.OK;
            }
            var at = location == null ? target.point() : location;
            Integer country = at.countryId();
            if (location != null) {
                country = territory(connection, at);
                if (!PointPolicy.canPlace(nationality(connection, actor), country)) return Result.DENIED;
            }
            var updated = new TeleportPoint(name, at.world(), at.dimension(), at.x(), at.y(), at.z(),
                    at.yaw(), at.pitch(), country, fee);
            if (target == null && !BalanceRepository.settleOn(connection, store.dialect(), actor, price, 0))
                return Result.INSUFFICIENT;
            points.write(connection, id, updated, target == null ? actor : null, target != null);
            return Result.OK;
        });
    }

    private Integer nationality(Connection connection, UUID actor) throws SQLException {
        try (var sql = connection.prepareStatement("SELECT country_id FROM nationalities WHERE player_uuid = ?"
                + store.dialect().forUpdate())) {
            sql.setString(1, actor.toString());
            try (var rows = sql.executeQuery()) {
                return rows.next() ? rows.getInt(1) : null;
            }
        }
    }

    private static Integer territory(Connection connection, TeleportPoint at) throws SQLException {
        try (var sql = connection.prepareStatement("SELECT country_id FROM territories WHERE world = ?"
                + " AND dimension = ? AND chunk_x = ? AND chunk_z = ?")) {
            sql.setString(1, at.world());
            sql.setString(2, at.dimension());
            sql.setInt(3, (int) Math.floor(at.x() / 16));
            sql.setInt(4, (int) Math.floor(at.z() / 16));
            try (var rows = sql.executeQuery()) {
                return rows.next() ? rows.getInt(1) : null;
            }
        }
    }
}
