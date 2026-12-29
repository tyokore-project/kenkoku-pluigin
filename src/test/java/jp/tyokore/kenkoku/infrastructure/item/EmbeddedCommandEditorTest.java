package jp.tyokore.kenkoku.infrastructure.item;

import java.util.List;
import java.util.Optional;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EmbeddedCommandEditorTest {
    private final EmbeddedCommandEditor editor = new EmbeddedCommandEditor();

    @Test void operatorsCanWriteCommands() {
        CommandSender admin = mock(CommandSender.class);
        when(admin.hasPermission(anyString())).thenReturn(true);
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.getItemMeta()).thenReturn(meta);
        when(item.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);

        editor.write(admin, item, new EmbeddedCommand(Trigger.ACQUIRE, true, List.of("say hi", "give @s minecraft:apple")));

        verify(data).set(eq(EmbeddedCommandEditor.TRIGGER_KEY), eq(PersistentDataType.STRING), eq("ACQUIRE"));
        verify(data).set(eq(EmbeddedCommandEditor.COMMANDS_KEY), eq(PersistentDataType.STRING),
                eq("say hi\ngive @s minecraft:apple"));
        verify(data).set(eq(EmbeddedCommandEditor.CONSUME_KEY), eq(PersistentDataType.BYTE), eq((byte) 1));
    }

    @Test void playersWithoutPermissionCannotChangeCommands() {
        CommandSender player = mock(CommandSender.class);
        when(player.hasPermission(anyString())).thenReturn(false);
        ItemStack item = mock(ItemStack.class);

        assertThrows(IllegalArgumentException.class,
                () -> editor.write(player, item, new EmbeddedCommand(Trigger.ACQUIRE, false, List.of("say hi"))));
        assertThrows(IllegalArgumentException.class, () -> editor.clear(player, item));
        verifyNoInteractions(item);
    }

    @Test void rejectsEmptySettings() {
        assertThrows(IllegalArgumentException.class, () -> new EmbeddedCommand(Trigger.ACQUIRE, false, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new EmbeddedCommand(Trigger.ACQUIRE, false, List.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> new EmbeddedCommand(Trigger.ACQUIRE, false, List.of("a\nb")));
    }

    @Test void readsStoredCommands() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(EmbeddedCommandEditor.TRIGGER_KEY, PersistentDataType.STRING)).thenReturn("USE");
        when(data.get(EmbeddedCommandEditor.COMMANDS_KEY, PersistentDataType.STRING)).thenReturn("say hi\nsay bye");
        when(data.get(EmbeddedCommandEditor.CONSUME_KEY, PersistentDataType.BYTE)).thenReturn((byte) 1);

        assertEquals(Optional.of(new EmbeddedCommand(Trigger.USE, true, List.of("say hi", "say bye"))),
                EmbeddedCommandEditor.read(item));
        assertEquals(Optional.empty(), EmbeddedCommandEditor.read(null));
    }

    @Test void readsSeveralTriggers() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(EmbeddedCommandEditor.TRIGGER_KEY, PersistentDataType.STRING)).thenReturn("PICKUP,USE");
        when(data.get(EmbeddedCommandEditor.COMMANDS_KEY, PersistentDataType.STRING)).thenReturn("say hi");

        assertEquals(java.util.Set.of(Trigger.PICKUP, Trigger.USE),
                EmbeddedCommandEditor.read(item).orElseThrow().triggers());
    }

    @Test void aMissingRemovalFlagMeansKeep() {
        ItemStack item = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(item.hasItemMeta()).thenReturn(true);
        when(item.getItemMeta()).thenReturn(meta);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        when(data.get(EmbeddedCommandEditor.TRIGGER_KEY, PersistentDataType.STRING)).thenReturn("PICKUP");
        when(data.get(EmbeddedCommandEditor.COMMANDS_KEY, PersistentDataType.STRING)).thenReturn("say hi");

        assertEquals(Optional.of(new EmbeddedCommand(Trigger.PICKUP, false, List.of("say hi"))),
                EmbeddedCommandEditor.read(item));
    }
}
