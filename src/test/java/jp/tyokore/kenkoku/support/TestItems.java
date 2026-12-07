package jp.tyokore.kenkoku.support;

import java.util.HashMap;
import java.util.EnumMap;
import java.util.Locale;
import org.bukkit.NamespacedKey;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import static org.mockito.Mockito.*;

public final class TestItems {
    private TestItems() {}
    private static final EnumMap<Material, Material> materials = new EnumMap<>(Material.class);

    private static synchronized Material material(Material type) {
        return materials.computeIfAbsent(type, key -> {
            var material = mock(Material.class);
            when(material.isAir()).thenReturn(key == Material.AIR || key == Material.CAVE_AIR || key == Material.VOID_AIR);
            when(material.getKey()).thenReturn(NamespacedKey.minecraft(key.name().toLowerCase(Locale.ROOT)));
            return material;
        });
    }

    public static ItemStack stack(Material type, int amount, String identifier) {
        var item = mock(ItemStack.class);
        var size = new AtomicInteger(amount);
        Material resolved = material(type);
        when(item.getType()).thenReturn(resolved);
        when(item.getAmount()).thenAnswer(call -> size.get());
        doAnswer(call -> { size.set(call.getArgument(0)); return null; }).when(item).setAmount(anyInt());
        when(item.clone()).thenAnswer(call -> stack(type, size.get(), identifier));
        when(item.hasItemMeta()).thenReturn(identifier != null);
        if (identifier != null) {
            var meta = mock(ItemMeta.class);
            var data = mock(PersistentDataContainer.class);
            when(meta.getPersistentDataContainer()).thenReturn(data);
            when(item.getItemMeta()).thenReturn(meta);
            when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenReturn(identifier);
        }
        when(item.isSimilar(any(ItemStack.class))).thenAnswer(call -> {
            ItemStack other = call.getArgument(0);
            return other != null && other.getType() == resolved && Objects.equals(ItemIdentity.get(other), identifier);
        });
        return item;
    }

    public static PlayerInventory inventory(ItemStack... items) {
        var inventory = mock(PlayerInventory.class);
        var contents = new AtomicReference<>(items.clone());
        when(inventory.getStorageContents()).thenAnswer(call -> contents.get().clone());
        doAnswer(call -> { contents.set(((ItemStack[]) call.getArgument(0)).clone()); return null; })
                .when(inventory).setStorageContents(any(ItemStack[].class));
        when(inventory.addItem(any(ItemStack.class))).thenAnswer(call -> {
            ItemStack incoming = call.getArgument(0);
            var overflow = new HashMap<Integer, ItemStack>();
            ItemStack[] slots = contents.get();
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] == null) { slots[i] = incoming.clone(); return overflow; }
            }
            overflow.put(0, incoming.clone());
            return overflow;
        });
        return inventory;
    }
}
