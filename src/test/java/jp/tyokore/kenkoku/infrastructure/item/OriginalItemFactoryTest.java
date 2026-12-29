package jp.tyokore.kenkoku.infrastructure.item;

import java.util.List;
import java.util.Map;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions.Definition;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OriginalItemFactoryTest {
    @Test void appliesDisplayDataAndIdentifierToTheItem() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);

        var definition = new Definition(5, "miner_potato", "minecraft:diamond_sword", "鉱夫のポテト",
                List.of("説明"), Map.of("kenkoku:custom", "value"), List.of());

        OriginalItemFactory.apply(item, definition);

        verify(meta).displayName(Component.text("鉱夫のポテト"));
        verify(meta).lore(List.of(Component.text("")
                .color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
                .append(Component.text("説明"))));
        verify(data).set(eq(NamespacedKey.fromString("kenkoku:custom")), eq(PersistentDataType.STRING), eq("value"));
        verify(data).set(eq(ItemIdentity.KEY), eq(PersistentDataType.STRING), eq("miner_potato"));
        verify(item, atLeastOnce()).setItemMeta(meta);
    }

    @Test void rendersKeyTokensAsKeybinds() {
        var expected = Component.text("")
                .color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
                .append(Component.keybind("key.sneak")).append(Component.text("+"))
                .append(Component.keybind("key.use")).append(Component.text(" で変更"));

        assertEquals(expected, OriginalItemFactory.loreLine("[key.sneak]+[key.use] で変更"));
        assertEquals(Component.text("")
                        .color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
                        .append(Component.text("そのまま")),
                OriginalItemFactory.loreLine("そのまま"));
    }

    @Test void keepsTypedCustomData() {
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        var key = NamespacedKey.fromString("kenkoku:sample");

        OriginalItemFactory.setData(data, key, "integer:7");
        OriginalItemFactory.setData(data, key, "long:100");
        OriginalItemFactory.setData(data, key, "byte:1");
        OriginalItemFactory.setData(data, key, "value");

        verify(data).set(key, PersistentDataType.INTEGER, 7);
        verify(data).set(key, PersistentDataType.LONG, 100L);
        verify(data).set(key, PersistentDataType.BYTE, (byte) 1);
        verify(data).set(key, PersistentDataType.STRING, "value");
        assertThrows(NumberFormatException.class, () -> OriginalItemFactory.setData(data, key, "integer:x"));
    }

    @Test void resolvesMaterialsAndKeepsThemDistinctFromIdentifiers() {
        assertEquals(Material.DIAMOND_SWORD, OriginalItemFactory.material("minecraft:diamond_sword"));
        assertThrows(IllegalArgumentException.class, () -> OriginalItemFactory.material("miner_potato"));
        assertThrows(IllegalArgumentException.class, () -> OriginalItemFactory.material("minecraft:not_a_real_item"));
    }
}
