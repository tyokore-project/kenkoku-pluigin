package jp.tyokore.kenkoku.domain.npc;

import java.util.Locale;

/**
 * How an NPC screen is drawn: the vanilla screen, a Skript chest menu, or the
 * plugin's own dialog. One type applies to the whole server.
 */
public enum NpcGuiType {
    NORMAL, SKRIPT, ORIGINAL;

    public static NpcGuiType parse(String value) {
        if (value == null || value.isBlank()) return NORMAL;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "npc.gui must be one of normal, skript, original: " + value, e);
        }
    }
}
