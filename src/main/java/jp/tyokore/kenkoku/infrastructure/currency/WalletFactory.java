package jp.tyokore.kenkoku.infrastructure.currency;

import jp.tyokore.kenkoku.infrastructure.item.ItemIdentity;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** The wallet item: leather horse armor carrying the wallet identifier. */
public final class WalletFactory {
    public static final String IDENTIFIER = "wallet";
    public static final Material MATERIAL = Material.LEATHER_HORSE_ARMOR;

    public ItemStack create() {
        ItemStack wallet = new ItemStack(MATERIAL);
        apply(wallet);
        return wallet;
    }

    static void apply(ItemStack wallet) {
        var meta = wallet.getItemMeta();
        if (meta == null) throw new IllegalArgumentException("Item does not support metadata");
        meta.displayName(Component.text("お財布"));
        if (!wallet.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected metadata");
        ItemIdentity.set(wallet, IDENTIFIER);
    }

    public static boolean isWallet(ItemStack item) {
        return item != null && item.getType() == MATERIAL && IDENTIFIER.equals(ItemIdentity.get(item));
    }
}
