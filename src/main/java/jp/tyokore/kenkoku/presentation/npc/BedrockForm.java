package jp.tyokore.kenkoku.presentation.npc;

import java.util.List;
import java.util.Comparator;
import java.util.stream.IntStream;
import jp.tyokore.kenkoku.presentation.npc.NpcDialog.Slot;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.logging.Level;
import jp.tyokore.kenkoku.presentation.command.GameError;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.geyser.api.connection.GeyserConnection;

final class BedrockForm {
    @FunctionalInterface
    interface LocaleResolver { String resolve(String key, String locale); }

    // Formatting-only prefixes remain invisible in the unmodified Bedrock form.
    static String marker(int code) {
        return "§0§2§6§b§" + Integer.toHexString(code) + "§r";
    }

    private static String clean(String value) {
        return value.replaceAll("§.", "");
    }

    static String icon(String key, String fallback) {
        if (key == null) return "textures/items/" + fallback;
        return switch (key) {
            case "stone", "dirt", "cobblestone", "sand", "gravel", "obsidian" -> "textures/blocks/" + key;
            case "diamond", "emerald", "gold_ingot", "iron_ingot", "potato", "apple", "bread", "bow",
                    "paper", "stick", "coal", "carrot", "wheat", "arrow", "ender_pearl" -> "textures/items/" + key;
            default -> key.matches("(wooden|stone|iron|golden|diamond|netherite)_(sword|axe|pickaxe|shovel|hoe)")
                    ? "textures/items/" + key.replace("wooden_", "wood_").replace("golden_", "gold_")
                    : "textures/items/" + fallback;
        };
    }

    static boolean connected(Player player) {
        return GeyserApi.api().isBedrockPlayer(player.getUniqueId());
    }

    static boolean show(Plugin plugin, Player player, NpcDialog.Screen screen, String title,
                        Component body, List<NpcDialog.Entry> rows, IntConsumer select) {
        var connection = GeyserApi.api().connectionByUuid(player.getUniqueId());
        if (connection == null) return false;
        IntConsumer reply = index -> plugin.getServer().getScheduler().runTask(plugin, () -> select.accept(index));
        try {
            if (send(GeyserConnection.class, connection, screen, title, body, rows, reply,
                    connection.languageCode(), null)) return true;
        } catch (ReflectiveOperationException | LinkageError failure) {
            plugin.getLogger().log(Level.WARNING, "Cannot send Geyser form: " + screen, failure);
        }
        select.accept(-1);
        player.sendMessage(GameError.component("画面を開けません。運営に連絡してください。"));
        return true;
    }

    static boolean send(Class<?> connectionType, Object connection, NpcDialog.Screen screen, String title,
                        Component body, List<NpcDialog.Entry> rows, IntConsumer reply) throws ReflectiveOperationException {
        return send(connectionType, connection, screen, title, body, rows, reply, null, null);
    }

    // Floodgate also bundles Cumulus. Every form type must come from the owner of sendForm.
    static boolean send(Class<?> connectionType, Object connection, NpcDialog.Screen screen, String title,
                        Component body, List<NpcDialog.Entry> rows, IntConsumer reply,
                        String locale, LocaleResolver resolver) throws ReflectiveOperationException {
        var loader = connectionType.getClassLoader();
        LocaleResolver locales = resolver != null ? resolver : locale == null ? null : geyserLocale(loader);
        var text = PlainTextComponentSerializer.builder().flattener(ComponentFlattener.basic().toBuilder()
                .mapper(TranslatableComponent.class, c -> name(c.key(), locale, locales)).build()).build();
        var form = loader.loadClass("org.geysermc.cumulus.form.Form");
        var simple = loader.loadClass("org.geysermc.cumulus.form.SimpleForm");
        var builder = loader.loadClass("org.geysermc.cumulus.form.SimpleForm$Builder");
        var image = loader.loadClass("org.geysermc.cumulus.util.FormImage");
        var clicked = loader.loadClass("org.geysermc.cumulus.response.SimpleFormResponse").getMethod("clickedButtonId");
        var menu = simple.getMethod("builder").invoke(null);
        boolean amounts = screen == NpcDialog.Screen.WALLET && rows.stream().anyMatch(r -> r.slot() == Slot.BACK);
        boolean candidates = screen == NpcDialog.Screen.MANAGE && rows.stream().anyMatch(r -> r.slot() == Slot.ROW);
        String layout = marker(amounts ? 10 : candidates ? 11 : screen.ordinal());
        builder.getMethod("title", String.class).invoke(menu, layout + "§6〔" + clean(title) + "〕");
        builder.getMethod("content", String.class).invoke(menu, text.serialize(body));
        String icon = switch (screen) {
            case SALES, TRADE, WALLET -> "gold_ingot";
            case WARP -> "ender_pearl";
            case COUNTRIES, MANAGE -> "book_normal";
            default -> "paper";
        };
        var texture = image.getMethod("of", String.class, String.class);
        var button = builder.getMethod("button", String.class, image);
        // Indexed grid cells use the first buttons. Translate replies back to the original session.
        var order = IntStream.range(0, rows.size()).boxed()
                .sorted(Comparator.comparing(i -> rows.get(i).slot() != Slot.ROW)).toList();
        int tab = 0;
        for (int index : order) {
            var row = rows.get(index);
            boolean active = NpcDialog.GOLD.equals(row.label().color());
            int role = switch (row.slot()) {
                case ROW -> 0;
                case TAB -> ++tab;
                case PREVIOUS -> 4;
                case NEXT -> 5;
                case LESS -> 6;
                case MORE -> 7;
                case COUNT -> 8;
                case EXECUTE -> 9;
                case BACK -> 10;
            };
            String label = marker(role) + (active ? "§6" : "") + clean(text.serialize(row.label()));
            button.invoke(menu, label, texture.invoke(null, "path", icon(row.icon(), icon)));
        }
        builder.getMethod("button", String.class).invoke(menu, marker(11) + "閉じる");
        Consumer<Object> selected = result -> {
            try {
                int index = (int) clicked.invoke(result);
                reply.accept(index >= 0 && index < order.size() ? order.get(index) : -1);
            } catch (ReflectiveOperationException failure) {
                reply.accept(-1);
                throw new IllegalStateException("Cannot read Geyser form response", failure);
            }
        };
        builder.getMethod("validResultHandler", Consumer.class).invoke(menu, selected);
        builder.getMethod("closedOrInvalidResultHandler", Runnable.class).invoke(menu, (Runnable) () -> reply.accept(-1));
        return (boolean) connectionType.getMethod("sendForm", form).invoke(connection, builder.getMethod("build").invoke(menu));
    }

    private static LocaleResolver geyserLocale(ClassLoader loader) {
        try {
            var method = Class.forName("org.geysermc.geyser.text.MinecraftLocale", false, loader)
                    .getMethod("getLocaleStringIfPresent", String.class, String.class);
            return (key, locale) -> {
                try { return (String) method.invoke(null, key, locale); }
                catch (ReflectiveOperationException | RuntimeException | LinkageError failure) { return null; }
            };
        } catch (ReflectiveOperationException | LinkageError failure) { return null; }
    }

    private static String name(String key, String locale, LocaleResolver resolver) {
        if (!key.startsWith("item.minecraft.") && !key.startsWith("block.minecraft.")) return key;
        String resolved = null;
        if (resolver != null && locale != null) {
            try { resolved = resolver.resolve(key, locale); } catch (RuntimeException | LinkageError failure) { resolved = null; }
        }
        if (resolved != null && !resolved.isBlank() && !resolved.equals(key)) return resolved;
        String prefix = key.startsWith("item.minecraft.") ? "item.minecraft." : "block.minecraft.";
        return key.substring(prefix.length()).replace('_', ' ');
    }
}
