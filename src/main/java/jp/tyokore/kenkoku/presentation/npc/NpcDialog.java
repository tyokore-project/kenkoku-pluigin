package jp.tyokore.kenkoku.presentation.npc;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

import io.papermc.paper.registry.data.dialog.body.DialogBody;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntConsumer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

public final class NpcDialog implements Listener {
    public enum Screen { SALES, TRADE, QUEST, COUNT, WARP, COUNTRIES, MANAGE, INBOX, ANSWER, WALLET }
    public enum Slot { ROW, TAB, PREVIOUS, NEXT, LESS, MORE, COUNT, EXECUTE, BACK }
    public record Entry(Component label, Component tooltip, Runnable action, Slot slot, String icon) {
        public Entry(Component label, Component tooltip, Runnable action) {
            this(label, tooltip, action, Slot.ROW, null);
        }
        public Entry(Slot slot, String label, Runnable action) {
            this(Component.text(label), Component.empty(), action, slot, null);
        }
        public Entry(String label, Runnable action) {
            this(Component.text(label), Component.empty(), action);
        }
    }
    public static final TextColor GOLD = TextColor.color(0xd9a441);
    private static final TextColor CREAM = TextColor.color(0xe8d8b0);
    static final UUID PACK = UUID.fromString("a60b52ef-8752-4479-a7db-890a8bea6c01");
    private final Set<UUID> loaded = new HashSet<>();
    private final Map<UUID, Object> current = new HashMap<>();
    private final Plugin plugin;

    public NpcDialog(Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void join(org.bukkit.event.player.PlayerJoinEvent event) {
        var url = plugin.getConfig().getString("npc.ui-pack-url", "");
        var hash = plugin.getConfig().getString("npc.ui-pack-sha1", "");
        if (!(url.startsWith("https://") || url.startsWith("http://")) || !hash.matches("[0-9a-fA-F]{40}")) return;
        var player = event.getPlayer();
        if (plugin.getServer().getPluginManager().isPluginEnabled("Geyser-Spigot")
                && BedrockForm.connected(player)) return;
        player.addResourcePack(PACK, url, java.util.HexFormat.of().parseHex(hash), "建国サーバーの画面装飾", false);
    }

    @EventHandler
    public void pack(PlayerResourcePackStatusEvent event) {
        if (!PACK.equals(event.getID())) return;
        var id = event.getPlayer().getUniqueId();
        if (event.getStatus() == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) loaded.add(id);
        else loaded.remove(id);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        var id = event.getPlayer().getUniqueId();
        loaded.remove(id);
        current.remove(id);
    }

    boolean decorated(Player player) {
        return loaded.contains(player.getUniqueId());
    }

    static int columns(List<Entry> rows, int maximum) {
        // Reserve room for the action row before selection so the product grid stays in place.
        var plain = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText();
        int widest = rows.stream().mapToInt(row -> plain.serialize(row.label()).codePoints()
                .map(cp -> cp == 32 ? 4 : cp < 128 ? 6 : 9).sum()).max().orElse(0);
        return Math.max(1, Math.min(maximum, 288 / (widest + 6)));
    }

    public static int pages(int size, int limit) {
        return Math.max(1, (size + limit - 1) / limit);
    }

    public static void navigation(List<Entry> rows, int page, int total, IntConsumer move) {
        if (page > 0) rows.add(new Entry(Slot.PREVIOUS, "前へ", () -> move.accept(page - 1)));
        if (page + 1 < total) rows.add(new Entry(Slot.NEXT, "次へ", () -> move.accept(page + 1)));
    }

    IntConsumer session(Player player, List<Entry> rows) {
        var id = player.getUniqueId();
        var token = new Object();
        current.put(id, token);
        return index -> {
            if (!current.remove(id, token) || !player.isOnline()) return;
            if (index >= 0 && index < rows.size()) rows.get(index).action().run();
        };
    }

    public void show(Player player, Screen screen, String title, Component body, ItemStack item,
                     List<Entry> rows, int columns) {
        var select = session(player, List.copyOf(rows));
        if (plugin.getServer().getPluginManager().isPluginEnabled("Geyser-Spigot")
                && BedrockForm.show(plugin, player, screen, title, body, rows, select)) return;
        var messages = new ArrayList<DialogBody>();
        Component heading = Component.text("〔" + title + "〕", GOLD);
        if (decorated(player)) {
            messages.add(DialogBody.plainMessage(heading));
            // Two halves fit the client glyph atlas. Compensate for the dialog warning icon.
            int code = 0xe100 + 2 * screen.ordinal();
            heading = Component.text("\ue121" + (char)code + "\ue120" + (char)(code+1) + "\ue122")
                    .font(Key.key("kenkoku:cloth"));
        }
        if (item != null) messages.add(DialogBody.item(item, null, false, false, 18, 18));
        messages.add(DialogBody.plainMessage(body.colorIfAbsent(CREAM), 300));
        var actions = new ArrayList<ActionButton>();
        for (int i = 0; i < rows.size(); i++) {
            var entry = rows.get(i);
            actions.add(button(player, entry.label(), entry.tooltip(), 288 / columns, select, i));
        }
        var close = button(player, Component.text("閉じる"), Component.empty(), 100, select, -1);

        var base = DialogBase.builder(heading).body(messages).canCloseWithEscape(true)
                .afterAction(DialogBase.DialogAfterAction.CLOSE).build();
        var type = actions.isEmpty() ? DialogType.notice(close)
                : DialogType.multiAction(actions).columns(columns).exitAction(close).build();
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private static ActionButton button(Player player, Component label, Component tooltip, int width, IntConsumer select, int index) {
        return ActionButton.builder(label.colorIfAbsent(CREAM)).tooltip(tooltip).width(width)
                .action(DialogAction.customClick((response, audience) -> { if (audience.equals(player)) select.accept(index); },
                        ClickCallback.Options.builder().uses(1).build())).build();
    }
}
