package jp.tyokore.kenkoku.infrastructure.item;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ItemIdentityTest {
    @Test void usesStoredIdentifierIndependentlyOfDisplayName() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        String[] value = {null};
        doAnswer(call -> { value[0] = call.getArgument(2); return null; })
                .when(data).set(eq(ItemIdentity.KEY), eq(PersistentDataType.STRING), anyString());
        when(data.get(ItemIdentity.KEY, PersistentDataType.STRING)).thenAnswer(call -> value[0]);
        assertNull(ItemIdentity.get(item));
        ItemIdentity.set(item, "quest_token");
        assertEquals("quest_token", ItemIdentity.get(item));
        meta.displayName(net.kyori.adventure.text.Component.text("Changed name"));
        assertEquals("quest_token", ItemIdentity.get(item));
        ItemIdentity.set(item, "another_token");
        assertEquals("another_token", ItemIdentity.get(item));
        assertThrows(IllegalArgumentException.class, () -> ItemIdentity.set(item, " "));
        assertNull(ItemIdentity.get(null));
        assertNull(ItemIdentity.get(mock(ItemStack.class)));
    }

    @Test void doesNotSilentlyAcceptUnsupportedMetadata() {
        ItemStack item = mock(ItemStack.class);
        assertThrows(IllegalArgumentException.class, () -> ItemIdentity.set(item, "id"));
    }
}
