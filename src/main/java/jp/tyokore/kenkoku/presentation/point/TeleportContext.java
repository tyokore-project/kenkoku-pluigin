package jp.tyokore.kenkoku.presentation.point;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;

/**
 * Hand-off from the teleport NPC to the Skript point GUI. It lives while the
 * GUI is open: closing the inventory clears it, a new NPC overwrites it, and
 * quitting or disabling the plugin clears it as a fallback.
 */
public final class TeleportContext {
    public record Context(int npcId, NpcFileDefinition.Option option) {
        public Context {
            if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
            Objects.requireNonNull(option);
        }
    }

    private static final Map<UUID, Context> CONTEXTS = new ConcurrentHashMap<>();

    private TeleportContext() {}

    public static void set(UUID player, Context context) {
        CONTEXTS.put(Objects.requireNonNull(player), Objects.requireNonNull(context));
    }

    /** Reads without consuming; several expressions may run during one command. */
    public static Optional<Context> peek(UUID player) {
        return Optional.ofNullable(CONTEXTS.get(Objects.requireNonNull(player)));
    }

    public static Optional<Context> take(UUID player) {
        return Optional.ofNullable(CONTEXTS.remove(Objects.requireNonNull(player)));
    }

    public static void clear() {
        CONTEXTS.clear();
    }
}
