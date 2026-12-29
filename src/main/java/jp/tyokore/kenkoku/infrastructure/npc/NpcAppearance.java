package jp.tyokore.kenkoku.infrastructure.npc;

import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Villager;

/** The appearance settings of one NPC, taken from its stored definition. */
public record NpcAppearance(String skin, int level, String profession) {
    public NpcAppearance {
        if (level < 1 || level > 5) throw new IllegalArgumentException("Villager level must be between 1 and 5");
        if (skin != null && skin.isBlank()) throw new IllegalArgumentException("Skin must be non-blank");
        if (profession != null && profession.isBlank()) {
            throw new IllegalArgumentException("Profession must be non-blank");
        }
    }

    public static NpcAppearance from(NpcFileDefinition definition) {
        return new NpcAppearance(definition.skin(), definition.level(), definition.profession());
    }

    public void apply(Villager villager) {
        villager.setVillagerLevel(level);
        if (skin != null) villager.setVillagerType(villagerType(skin));
        if (profession != null) villager.setProfession(profession(profession));
    }

    static Villager.Type villagerType(String skin) {
        Key key = skin.contains(":") ? NamespacedKey.fromString(skin) : NamespacedKey.minecraft(skin);
        Villager.Type value = key == null ? null : Registry.VILLAGER_TYPE.get(key);
        if (value == null) throw new IllegalArgumentException("Unknown villager type " + skin);
        return value;
    }

    static Villager.Profession profession(String profession) {
        Key key = profession.contains(":") ? NamespacedKey.fromString(profession) : NamespacedKey.minecraft(profession);
        Villager.Profession value = key == null ? null : Registry.VILLAGER_PROFESSION.get(key);
        if (value == null) throw new IllegalArgumentException("Unknown villager profession " + profession);
        return value;
    }
}
