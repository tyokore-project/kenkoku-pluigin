package jp.tyokore.kenkoku.infrastructure.npc;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Assigns integer IDs to file definitions.
 * Explicit IDs win; omitted IDs are allocated above every known ID so a new
 * definition never inherits the player counts of a deleted one.
 * Identity to ID assignments are retained by this instance, so re-reading the
 * same definition never duplicates it under a second ID. Persisting the map
 * across restarts belongs to the definition repository (P032).
 * An explicit ID must not reuse a known ID owned by another definition or an
 * ID whose owner is unknown, because replacing that row would attach existing
 * player data to the new definition.
 */
public final class DefinitionIdAllocator {
    private final Set<Integer> used = new HashSet<>();
    private final Map<Integer, String> owners = new HashMap<>();
    private final Map<String, Integer> identities = new HashMap<>();

    public DefinitionIdAllocator(Collection<Integer> knownIds) {
        this(Map.of(), knownIds);
    }

    /** Restores assignments saved by a previous run so reloads keep their IDs. */
    public DefinitionIdAllocator(Map<String, Integer> assignments, Collection<Integer> knownIds) {
        used.addAll(knownIds);
        assignments.forEach((identity, id) -> {
            if (identity == null || identity.isBlank() || id == null || id <= 0) {
                throw new IllegalArgumentException("Invalid stored definition ID assignment");
            }
            used.add(id);
            identities.put(identity, id);
            owners.put(id, identity);
        });
    }

    /** The current identity to ID assignments, to be persisted by the caller. */
    public synchronized Map<String, Integer> assignments() {
        return Map.copyOf(identities);
    }

    public synchronized int resolve(String identity, Integer explicitId) {
        if (identity == null || identity.isBlank()) throw new IllegalArgumentException("Definition identity is required");
        if (explicitId != null) {
            if (explicitId <= 0) throw new IllegalArgumentException("Definition ID must be positive");
            String owner = owners.get(explicitId);
            if (used.contains(explicitId) && !identity.equals(owner)) {
                throw new IllegalArgumentException(owner == null
                        ? "Definition ID " + explicitId + " already exists without an owner"
                        : "Definition ID " + explicitId + " is already used by " + owner);
            }
            identities.put(identity, explicitId);
            owners.put(explicitId, identity);
            used.add(explicitId);
            return explicitId;
        }
        Integer retained = identities.get(identity);
        if (retained != null) return retained;
        int next = used.stream().mapToInt(Integer::intValue).max().orElse(0);
        if (next == Integer.MAX_VALUE) throw new IllegalStateException("No definition ID is left");
        next++;
        identities.put(identity, next);
        owners.put(next, identity);
        used.add(next);
        return next;
    }
}
