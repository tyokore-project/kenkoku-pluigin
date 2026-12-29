package jp.tyokore.kenkoku.presentation.npc;

import jp.tyokore.kenkoku.presentation.command.GameError;
import java.sql.SQLException;
import jp.tyokore.kenkoku.domain.npc.NpcDefinition;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.npc.NpcAppearance;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcSpawner;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Places stored NPC definitions, from a spawn egg or from the command. */
public final class NpcSpawnEggListener implements Listener {
    public static final String PERMISSION = "kenkoku.npc.spawn";
    public static final String IDENTIFIER = "npc_spawn_egg";
    public static final NamespacedKey NPC_ID_KEY = new NamespacedKey("kenkoku", "npc_id");

    private final NpcDefinitionRepository definitions;
    private final NpcSpawner spawner;

    public NpcSpawnEggListener(NpcDefinitionRepository definitions, NpcSpawner spawner) {
        this.definitions = definitions;
        this.spawner = spawner;
    }

    public static ItemStack egg(int npcId) {
        if (npcId <= 0) throw new IllegalArgumentException("NPC ID must be positive");
        var definition = jp.tyokore.kenkoku.infrastructure.item.SystemItems.spawnEgg();
        ItemStack egg = new ItemStack(definition.material());
        ItemMeta meta = egg.getItemMeta();
        if (meta == null) throw new IllegalStateException("Spawn egg does not support metadata");
        var values = java.util.Map.of("id", String.valueOf(npcId));
        meta.displayName(Component.text(definition.renderName(values)));
        meta.lore(definition.renderLore(values).stream()
                .map(jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory::loreLine).toList());
        meta.getPersistentDataContainer().set(NPC_ID_KEY, PersistentDataType.INTEGER, npcId);
        egg.setItemMeta(meta);
        ItemIdentity.set(egg, IDENTIFIER);
        return egg;
    }

    public static Integer npcId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        Integer npcId = meta.getPersistentDataContainer().get(NPC_ID_KEY, PersistentDataType.INTEGER);
        if (npcId == null) return null;
        String identity = ItemIdentity.get(item);
        // Eggs made before the identifier existed carry only kenkoku:npc_id.
        return identity == null || IDENTIFIER.equals(identity) ? npcId : null;
    }

    /** Shared by the egg and the command. Returns false when nothing was spawned. */
    public boolean place(Player player, int npcId, Location location) {
        if (!player.hasPermission(PERMISSION)) {
            player.sendMessage(GameError.format("権限がありません。"));
            return false;
        }
        try {
            var stored = definitions.npc(npcId);
            if (stored.isEmpty()) {
                player.sendMessage(GameError.format("未登録の NPC ID です: " + npcId));
                return false;
            }
            var definition = stored.get();
            spawner.spawn(new NpcDefinition(definition.id(), definition.name()), NpcAppearance.from(definition),
                    location);
            return true;
        } catch (SQLException e) {
            player.sendMessage(GameError.format("NPC 定義の取得に失敗しました。"));
            return false;
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Integer npcId = npcId(event.getItem());
        if (npcId == null) return;
        event.setCancelled(true);
        Block block = event.getClickedBlock();
        if (block == null) return;
        Player player = event.getPlayer();
        Location location = block.getRelative(event.getBlockFace()).getLocation().add(0.5, 0, 0.5);
        location.setYaw(player.getLocation().getYaw());
        if (place(player, npcId, location) && player.getGameMode() != GameMode.CREATIVE) {
            ItemStack item = event.getItem();
            item.setAmount(item.getAmount() - 1);
        }
    }
}
