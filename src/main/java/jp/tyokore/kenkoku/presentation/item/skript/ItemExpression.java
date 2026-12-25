package jp.tyokore.kenkoku.presentation.item.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import java.sql.SQLException;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import org.bukkit.Material;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;

/**
 * The item for a key: a vanilla material or an original item identifier.
 * Returns nothing for an unknown key so scripts can fall back.
 */
public final class ItemExpression extends SimpleExpression<ItemStack> {
    private static OriginalItemRepository items;
    private static OriginalItemFactory factory;

    private Expression<String> key;

    public static void register(OriginalItemRepository repository, OriginalItemFactory itemFactory) {
        items = repository;
        factory = itemFactory;
        Skript.registerExpression(ItemExpression.class, ItemStack.class, ExpressionType.COMBINED,
                "[kenkoku] item %string%");
    }

    @SuppressWarnings("unchecked")
    @Override
    public boolean init(Expression<?>[] expressions, int matchedPattern, Kleenean isDelayed, ParseResult parseResult) {
        key = (Expression<String>) expressions[0];
        return true;
    }

    @Override
    protected ItemStack[] get(Event event) {
        String value = key.getSingle(event);
        if (value == null || items == null) return new ItemStack[0];
        Material material = Material.matchMaterial(value);
        if (material != null) return new ItemStack[] {new ItemStack(material)};
        try {
            return items.find(value)
                    .map(definition -> new ItemStack[] {factory.create(definition)})
                    .orElseGet(() -> new ItemStack[0]);
        } catch (SQLException e) {
            java.util.logging.Logger.getLogger(ItemExpression.class.getName()).log(
                    java.util.logging.Level.WARNING, "Skript database operation failed", e);
            return new ItemStack[0];
        }
    }

    @Override
    public boolean isSingle() {
        return true;
    }

    @Override
    public Class<? extends ItemStack> getReturnType() {
        return ItemStack.class;
    }

    @Override
    public String toString(Event event, boolean debug) {
        return "kenkoku item " + key;
    }
}
