package jp.tyokore.kenkoku.application.role;

import java.sql.SQLException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.role.RoleDefinitionReader;
import jp.tyokore.kenkoku.infrastructure.role.RoleRepository;

/**
 * Role definitions (master data) plus assignments (variable data).
 * Unknown role IDs are rejected on assign (removal stays possible);
 * assignments left without a definition are warned about once per role ID
 * and never deleted automatically.
 */
public final class RoleService {
    private final RoleRepository repository;
    private final Logger logger;
    private final Set<String> warnedOrphans = new LinkedHashSet<>();
    private volatile Map<String, RoleDefinition> definitions;

    public RoleService(RoleRepository repository, Map<String, RoleDefinition> definitions, Logger logger) {
        this.repository = Objects.requireNonNull(repository);
        this.logger = logger != null ? logger : Logger.getLogger(RoleService.class.getName());
        replace(Objects.requireNonNull(definitions));
    }

    public Map<String, RoleDefinition> definitions() {
        return Collections.unmodifiableMap(new TreeMap<>(definitions));
    }

    public Optional<RoleDefinition> find(String roleId) {
        return Optional.ofNullable(definitions.get(roleId));
    }

    public void assign(UUID player, String roleId) throws SQLException {
        requireKnown(roleId);
        repository.assign(player, roleId);
    }

    /** Removal stays possible for roles deleted from definitions (orphans are never auto-deleted). */
    public void remove(UUID player, String roleId) throws SQLException {
        repository.remove(player, roleId);
    }

    public List<String> rolesOf(UUID player) throws SQLException {
        return repository.rolesOf(player);
    }

    public List<RoleRepository.Assignment> allAssignments() throws SQLException {
        return repository.allAssignments();
    }

    /** Union of permissions of the player's defined roles. Orphans contribute none. */
    public Set<String> permissionsOf(UUID player) throws SQLException {
        var permissions = new LinkedHashSet<String>();
        for (String roleId : repository.rolesOf(player)) {
            var definition = definitions.get(roleId);
            if (definition == null) {
                warnOrphan(roleId);
                continue;
            }
            permissions.addAll(definition.permissions());
        }
        return Collections.unmodifiableSet(permissions);
    }

    /**
     * Replaces the definitions from a reader result, logs every reader error
     * as a warning, and warns about assignments whose role no longer exists.
     * A whole-file failure ({@code fileOk=false}) keeps the old definitions
     * and returns {@code false}; individual invalid roles are isolated.
     */
    public boolean reloadFrom(RoleDefinitionReader.LoadResult result) throws SQLException {
        Objects.requireNonNull(result);
        for (String error : result.errors()) logger.warning("Role definition: " + error);
        if (!result.fileOk()) return false;
        replace(result.definitions());
        warnedOrphans.clear();
        warnOrphans();
        return true;
    }

    private void warnOrphans() throws SQLException {
        for (var assignment : repository.allAssignments()) warnOrphan(assignment.roleId());
    }

    private void warnOrphan(String roleId) {
        if (definitions.containsKey(roleId) || !warnedOrphans.add(roleId)) return;
        logger.warning("Assigned role has no definition (kept as-is): " + roleId);
    }

    private void requireKnown(String roleId) {
        if (roleId == null || !definitions.containsKey(roleId)) {
            throw new IllegalArgumentException("未知の役職です: " + roleId);
        }
    }

    private void replace(Map<String, RoleDefinition> source) {
        definitions = Collections.unmodifiableMap(new LinkedHashMap<>(source));
    }
}
