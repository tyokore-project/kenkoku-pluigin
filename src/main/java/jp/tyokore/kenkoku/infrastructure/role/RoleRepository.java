package jp.tyokore.kenkoku.infrastructure.role;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

/** Player role assignments (variable data) in {@code player_roles}. */
public final class RoleRepository {
    public record Assignment(UUID player, String roleId) {}

    private final JdbcStore store;

    public RoleRepository(JdbcStore store) throws SQLException {
        this.store = Objects.requireNonNull(store);
        store.execute(connection -> {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS player_roles (
                        player_uuid VARCHAR(36) NOT NULL,
                        role_id VARCHAR(255) NOT NULL,
                        PRIMARY KEY (player_uuid, role_id)
                    )
                    """);
            }
            return null;
        });
    }

    /** Idempotent: assigning the same role again changes nothing. */
    public void assign(UUID player, String roleId) throws SQLException {
        require(player, roleId);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(store.dialect().insertIgnoringDuplicates(
                    "INSERT INTO player_roles (player_uuid, role_id) VALUES (?, ?)"))) {
                statement.setString(1, player.toString());
                statement.setString(2, roleId);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public void remove(UUID player, String roleId) throws SQLException {
        require(player, roleId);
        store.execute(connection -> {
            try (var statement = connection.prepareStatement(
                    "DELETE FROM player_roles WHERE player_uuid = ? AND role_id = ?")) {
                statement.setString(1, player.toString());
                statement.setString(2, roleId);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public List<String> rolesOf(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        return store.execute(connection -> {
            var roles = new ArrayList<String>();
            try (var statement = connection.prepareStatement(
                    "SELECT role_id FROM player_roles WHERE player_uuid = ? ORDER BY role_id")) {
                statement.setString(1, player.toString());
                try (var result = statement.executeQuery()) {
                    while (result.next()) roles.add(result.getString(1));
                }
            }
            return roles;
        });
    }

    public List<Assignment> allAssignments() throws SQLException {
        return store.execute(connection -> {
            var assignments = new ArrayList<Assignment>();
            try (var statement = connection.createStatement();
                    var result = statement.executeQuery(
                            "SELECT player_uuid, role_id FROM player_roles ORDER BY player_uuid, role_id")) {
                while (result.next()) {
                    assignments.add(new Assignment(UUID.fromString(result.getString(1)), result.getString(2)));
                }
            }
            return assignments;
        });
    }

    private static void require(UUID player, String roleId) {
        Objects.requireNonNull(player);
        if (roleId == null || !RoleDefinition.ID_PATTERN.matcher(roleId).matches()) {
            throw new IllegalArgumentException("role ID must match [a-z0-9_-]{1,255}: " + roleId);
        }
    }
}
