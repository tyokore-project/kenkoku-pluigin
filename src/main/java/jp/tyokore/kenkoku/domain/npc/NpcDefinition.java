package jp.tyokore.kenkoku.domain.npc;

public record NpcDefinition(int id, String name) {
    public NpcDefinition {
        if (id <= 0) throw new IllegalArgumentException("NPC definition ID must be positive");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("NPC name must not be empty");
    }
}
