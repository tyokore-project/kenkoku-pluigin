package jp.tyokore.kenkoku.presentation.trade;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One-shot hand-off from the NPC interaction to the Skript trade GUI.
 * A player typing the command has no context, so it cannot be reused.
 */
public final class TradeContext {
    public record Context(int npcId, UUID entityId) {
        public Context {
            if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
            Objects.requireNonNull(entityId);
        }
    }

    private static final Map<UUID, Context> CONTEXTS = new ConcurrentHashMap<>();

    private TradeContext() {}

    public static void set(UUID player, Context context) {
        CONTEXTS.put(Objects.requireNonNull(player), Objects.requireNonNull(context));
    }

    /** Returns and clears the context. */
    public static Optional<Context> take(UUID player) {
        return Optional.ofNullable(CONTEXTS.remove(Objects.requireNonNull(player)));
    }

    public static void clear() {
        CONTEXTS.clear();
    }
}
