package jp.tyokore.kenkoku.presentation.point;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hand-off from the teleport NPC to the Skript point GUI. The listener clears
 * it after the command, so a player typing the command has no context.
 */
public final class TeleportContext {
    public record Context(int npcId, double radius, boolean distancePricing) {
        public Context {
            if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
            if (Double.isNaN(radius) || radius < -1) {
                throw new IllegalArgumentException("Radius must be -1 or non-negative");
            }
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
