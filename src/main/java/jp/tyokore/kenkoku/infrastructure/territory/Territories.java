package jp.tyokore.kenkoku.infrastructure.territory;

import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

public interface Territories {
    record Plot(String world, String dimension, int x, int z) {
        public Plot {
            if (world.isBlank() || dimension.isBlank() || world.length() > 255 || dimension.length() > 255)
                throw new IllegalArgumentException("ワールドまたはディメンションが不正です。");
        }
    }
    record Owner(int id, String name) {}

    Optional<Owner> owner(Plot plot) throws SQLException;
    boolean canBuild(UUID actor, Plot plot) throws SQLException;
    Owner kingdom(UUID actor) throws SQLException;
    long claim(UUID actor, int country, Plot plot, long price) throws SQLException;
    void release(UUID actor, int country, Plot plot) throws SQLException;
}
