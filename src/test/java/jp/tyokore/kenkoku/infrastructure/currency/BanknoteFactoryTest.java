package jp.tyokore.kenkoku.infrastructure.currency;

import java.util.List;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BanknoteFactoryTest {
    private final BanknoteFactory notes = new BanknoteFactory(new CurrencySettings("共通通貨", "G"));

    @Test void writesTheValueAndTheConfiguredUnit() {
        ItemStack note = note();
        ItemMeta meta = note.getItemMeta();
        PersistentDataContainer data = meta.getPersistentDataContainer();

        notes.apply(note, 250);

        verify(meta).displayName(Component.text("共通通貨:250 G"));
        verify(meta).lore(List.of(Component.text("")
                .color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
                .append(Component.text("右クリック / タップで入金"))));
        verify(data).set(eq(BanknoteFactory.VALUE_KEY), eq(PersistentDataType.LONG), eq(250L));
        verify(data).set(eq(ItemIdentity.KEY), eq(PersistentDataType.STRING), eq("banknote"));
    }

    @Test void usesAnotherConfiguredUnit() {
        ItemStack note = note();
        new BanknoteFactory(new CurrencySettings("建国コイン", "枚")).apply(note, 3);
        verify(note.getItemMeta()).lore(List.of(Component.text("")
                .color(NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false)
                .append(Component.text("右クリック / タップで入金"))));
    }

    @Test void rejectsNonPositiveValues() {
        ItemStack note = note();
        assertThrows(IllegalArgumentException.class, () -> notes.apply(note, 0));
        assertThrows(IllegalArgumentException.class, () -> notes.apply(note, -5));
    }

    @Test void readsTheStoredValue() {
        ItemStack note = note();
        PersistentDataContainer data = note.getItemMeta().getPersistentDataContainer();
        when(data.get(BanknoteFactory.VALUE_KEY, PersistentDataType.LONG)).thenReturn(120L);

        assertEquals(120, BanknoteFactory.value(note));
        assertThrows(IllegalArgumentException.class, () -> BanknoteFactory.value(null));
        assertThrows(IllegalArgumentException.class, () -> BanknoteFactory.value(mock(ItemStack.class)));
    }

    @Test void sameUnitAndAmountStillKeepTheIssuingCurrency() {
        var note = note();
        var data = note.getItemMeta().getPersistentDataContainer();
        String id = java.util.UUID.randomUUID().toString();
        var coin = new jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin(id, "1", "青空貨", "G", 1, 2, 0, 0, 30);
        notes.apply(note, 10, coin);
        verify(data).set(BanknoteFactory.COIN_KEY, PersistentDataType.STRING, id);
        verify(note.getItemMeta()).displayName(Component.text("青空貨:10 G"));
        when(data.has(BanknoteFactory.COIN_KEY)).thenReturn(true);
        when(data.get(BanknoteFactory.COIN_KEY, PersistentDataType.STRING)).thenReturn(id, "G");
        assertEquals(id, BanknoteFactory.currencyId(note));
        assertThrows(IllegalArgumentException.class, () -> BanknoteFactory.currencyId(note));
    }

    private static ItemStack note() {
        ItemStack note = mock(ItemStack.class);
        ItemMeta meta = mock(ItemMeta.class);
        PersistentDataContainer data = mock(PersistentDataContainer.class);
        when(note.getItemMeta()).thenReturn(meta);
        when(note.hasItemMeta()).thenReturn(true);
        when(note.setItemMeta(meta)).thenReturn(true);
        when(meta.getPersistentDataContainer()).thenReturn(data);
        return note;
    }
}
