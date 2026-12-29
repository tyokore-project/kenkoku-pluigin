package jp.tyokore.kenkoku.presentation.point;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;

/**
 * The vanilla merchant screen used as the teleport list. The trade ticket is
 * only the display gate: the listener cancels the trade and teleports, so the
 * ticket is never consumed.
 */
public final class PointMerchantView {
    public static final NamespacedKey DISPLAY_KEY = new NamespacedKey("kenkoku", "display_point_id");
    static final NamespacedKey VIEW_KEY = new NamespacedKey("kenkoku", "point_view");

    public record Offer(int pointId, int order, ItemStack display) {
        public Offer {
            if (pointId <= 0 || order < 0) throw new IllegalArgumentException("Invalid point ID or order");
            Objects.requireNonNull(display);
        }
    }

    private final String viewId = UUID.randomUUID().toString();
    private final Merchant merchant;
    private final List<Integer> pointIds;

    public PointMerchantView(Merchant merchant, List<Offer> offers, ItemStack ticket) {
        this.merchant = Objects.requireNonNull(merchant);
        Objects.requireNonNull(ticket);
        var ids = new HashSet<Integer>();
        var orders = new HashSet<Integer>();
        for (Offer offer : offers) {
            if (!ids.add(offer.pointId()) || !orders.add(offer.order())) {
                throw new IllegalArgumentException("Duplicate point ID or display order");
            }
        }
        var ordered = offers.stream().sorted(Comparator.comparingInt(Offer::order)).toList();
        pointIds = ordered.stream().map(Offer::pointId).toList();
        var recipes = new ArrayList<MerchantRecipe>();
        for (Offer offer : ordered) {
            ItemStack display = offer.display().clone();
            var meta = display.getItemMeta();
            if (meta == null) throw new IllegalArgumentException("Point display must support metadata");
            meta.getPersistentDataContainer().set(DISPLAY_KEY, PersistentDataType.INTEGER, offer.pointId());
            meta.getPersistentDataContainer().set(VIEW_KEY, PersistentDataType.STRING, viewId);
            if (!display.setItemMeta(meta)) throw new IllegalArgumentException("Point display rejected metadata");
            var recipe = new MerchantRecipe(display, 0, Integer.MAX_VALUE, false, 0, 0f, true);
            recipe.addIngredient(ticket.clone());
            recipes.add(recipe);
        }
        merchant.setRecipes(recipes);
    }

    String viewId() { return viewId; }

    public Merchant merchant() { return merchant; }

    public Integer pointId(int recipeIndex) {
        return recipeIndex >= 0 && recipeIndex < pointIds.size() ? pointIds.get(recipeIndex) : null;
    }
}
