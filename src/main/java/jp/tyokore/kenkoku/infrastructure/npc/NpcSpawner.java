package jp.tyokore.kenkoku.infrastructure.npc;

import jp.tyokore.kenkoku.domain.npc.NpcDefinition;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;

public final class NpcSpawner {
    public static final String MANAGED_TAG = "kenkoku_npc";
    public static final NamespacedKey ID_KEY = new NamespacedKey("kenkoku", "npc_id");

    public Villager spawn(NpcDefinition definition, Location location) {
        return spawn(definition, null, location);
    }

    public Villager spawn(NpcDefinition definition, NpcAppearance appearance, Location location) {
        if (location.getWorld() == null) throw new IllegalArgumentException("NPC world must be loaded");
        location.checkFinite();
        return location.getWorld().spawn(location, Villager.class, npc -> {
            npc.getPersistentDataContainer().set(ID_KEY, PersistentDataType.INTEGER, definition.id());
            npc.addScoreboardTag(MANAGED_TAG);
            npc.customName(Component.text(definition.name()));
            npc.setCustomNameVisible(true);
            npc.setAI(false);
            npc.setInvulnerable(false); // hittable on purpose; the interaction listener cancels the damage
            npc.setPersistent(true);
            npc.setRemoveWhenFarAway(false);
            if (appearance != null) appearance.apply(npc);
            // No vanilla trades: the custom view sets its own recipes when opened.
            npc.setRecipes(java.util.List.of());
        });
    }

    public static Integer definitionId(Entity entity) {
        if (entity == null || !entity.getScoreboardTags().contains(MANAGED_TAG)) return null;
        Integer id = entity.getPersistentDataContainer().get(ID_KEY, PersistentDataType.INTEGER);
        return id != null && id > 0 ? id : null;
    }

    public static boolean isManaged(Entity entity) {
        return definitionId(entity) != null;
    }
}
