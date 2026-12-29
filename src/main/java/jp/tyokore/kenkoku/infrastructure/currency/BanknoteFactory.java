package jp.tyokore.kenkoku.infrastructure.currency;

import java.util.Map;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/** The banknote item: a currency value on the configured base item. Every creation path uses this factory. */
public final class BanknoteFactory {
    public static final String IDENTIFIER = "banknote";
    public static final NamespacedKey VALUE_KEY = new NamespacedKey("kenkoku", "banknote_value");

    static final NamespacedKey COIN_KEY = new NamespacedKey("kenkoku", "banknote_currency");

    private final CurrencySettings currency;

    public BanknoteFactory(CurrencySettings currency) {
        this.currency = currency;
    }

    public ItemStack create(long value) {
        ItemStack note = new ItemStack(SystemItems.banknote().material());
        apply(note, value);
        return note;
    }

    public ItemStack create(long value, Coin coin) {
        var note = new ItemStack(SystemItems.banknote().material());
        apply(note, value, coin);
        return note;
    }

    public static String currencyId(ItemStack note) {
        var data = note.getItemMeta().getPersistentDataContainer();
        if (!data.has(COIN_KEY)) return "G";
        String id = data.get(COIN_KEY, PersistentDataType.STRING);
        if (id == null || !java.util.UUID.fromString(id).toString().equals(id))
            throw new IllegalArgumentException("Invalid banknote currency");
        return id;
    }

    void apply(ItemStack note, long value) {
        apply(note, value, null);
    }

    void apply(ItemStack note, long value, Coin coin) {
        var currency = coin == null ? this.currency : new CurrencySettings(coin.name(), coin.unit());
        if (value <= 0) throw new IllegalArgumentException("Banknote value must be positive");
        var definition = SystemItems.banknote();
        var values = Map.of(
                "currency", currency.name(),
                "value", String.valueOf(value),
                "unit", currency.unit());
        var meta = note.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        if (coin != null && coin.org() != null)
            meta.getPersistentDataContainer().set(COIN_KEY, PersistentDataType.STRING, coin.id());
        meta.displayName(Component.text(definition.renderName(values)));
        // A fixed text reads the same on Java and Bedrock, where keybinds do not.
        meta.lore(definition.renderLore(values).stream().map(OriginalItemFactory::loreLine).toList());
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
