package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.SystemItems;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;

/** The wallet item: the configured base item carrying the wallet identifier. */
public final class WalletFactory {
    public static final String IDENTIFIER = "wallet";

    private WalletFactory() {}

    public static ItemStack create() {
        ItemStack wallet = new ItemStack(SystemItems.wallet().material());
        apply(wallet);
        return wallet;
    }

    static void apply(ItemStack wallet) {
        var definition = SystemItems.wallet();
        var meta = wallet.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text(definition.name()));
        if (!definition.lore().isEmpty()) {
            // Same white, non-italic style as the other system items.
            meta.lore(definition.lore().stream().map(OriginalItemFactory::loreLine).toList());
        }
        if (!wallet.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(wallet, IDENTIFIER);
    }

    public static boolean isWallet(ItemStack item) {
        return item != null && item.getType() == SystemItems.wallet().material()
                && IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
