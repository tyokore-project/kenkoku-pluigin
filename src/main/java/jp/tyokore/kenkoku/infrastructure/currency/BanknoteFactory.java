package jp.tyokore.kenkoku.infrastructure.currency;

import java.util.List;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** The banknote item: paper carrying a currency value. Every creation path uses this factory. */
public final class BanknoteFactory {
    public static final String IDENTIFIER = "banknote";
    public static final Material MATERIAL = Material.PAPER;
    public static final NamespacedKey VALUE_KEY = new NamespacedKey("kenkoku", "banknote_value");

    private final CurrencySettings currency;

    public BanknoteFactory(CurrencySettings currency) {
        this.currency = currency;
    }

    public ItemStack create(long value) {
        ItemStack note = new ItemStack(MATERIAL);
        apply(note, value);
        return note;
    }

    void apply(ItemStack note, long value) {
        if (value <= 0) throw new IllegalArgumentException("Banknote value must be positive");
        var meta = note.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(currency.name() + ":" + currency.display(value)));
        // A fixed text reads the same on Java and Bedrock, where keybinds do not.
        meta.lore(List.of(jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory.loreLine("右クリック / タップで入金")));
        meta.getPersistentDataContainer().set(VALUE_KEY, PersistentDataType.LONG, value);
        if (!note.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(note, IDENTIFIER);
    }

    public static long value(ItemStack note) {
        if (note == null || !note.hasItemMeta()) throw new IllegalArgumentException("Not a banknote");
        var meta = note.getItemMeta();
        Long value = meta == null ? null : meta.getPersistentDataContainer().get(VALUE_KEY, PersistentDataType.LONG);
        if (value == null || value <= 0) throw new IllegalArgumentException("Not a banknote");
        return value;
    }
}
