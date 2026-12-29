package jp.tyokore.kenkoku.infrastructure.point;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;

public interface PlayerPoints {
    enum Result { OK, DENIED, TOO_CLOSE, DUPLICATE, LIMIT, INSUFFICIENT, INVALID }
    List<StoredPoint> owned(UUID actor) throws SQLException;
    Result register(UUID actor, TeleportPoint point) throws SQLException;
    Result move(UUID actor, StoredPoint target, TeleportPoint location) throws SQLException;
    Result rename(UUID actor, StoredPoint target, String name) throws SQLException;
    Result fee(UUID actor, StoredPoint target, long amount) throws SQLException;
    Result delete(UUID actor, StoredPoint target) throws SQLException;
}
