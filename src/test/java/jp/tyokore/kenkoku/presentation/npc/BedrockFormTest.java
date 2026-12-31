package jp.tyokore.kenkoku.presentation.npc;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import net.kyori.adventure.text.Component;
import org.geysermc.api.connection.Connection;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.form.impl.simple.SimpleFormDefinition;
import org.junit.jupiter.api.Test;

class BedrockFormTest {
    private static final List<NpcDialog.Entry> ROWS = List.of(
            new NpcDialog.Entry("鉄の剣 5 G", () -> {}), new NpcDialog.Entry("戻る", () -> {}));

    @Test void imageButtonsAndCancellationUseTheSharedIndices() throws Exception {
        for (var screen : NpcDialog.Screen.values()) {
            var selected = new ArrayList<Integer>();
            var form = (SimpleForm) send(Connection.class, screen, selected);
            assertEquals("所持金 1,000 G", form.content());
            assertTrue(form.title().startsWith(BedrockForm.marker(screen == NpcDialog.Screen.MANAGE ? 11 : screen.ordinal())));
            assertEquals("鉄の剣 5 G", form.buttons().getFirst().text().replaceAll("§.", ""));
            assertNotNull(form.buttons().getFirst().image());
            assertEquals(3, form.buttons().size());
            for (var response : List.of("0", "1", "2", "null"))
                SimpleFormDefinition.instance().handleFormResponse(form, response);
            assertEquals(List.of(0, 1, -1, -1), selected);
        }
    }

    @Test void usesGeysersCopyWhenAnotherPluginAlsoProvidesCumulus() throws Exception {
        var jar = System.getProperty("geyser.test.jar");
        URL[] urls = jar == null ? new URL[]{Connection.class.getProtectionDomain().getCodeSource().getLocation(),
                SimpleForm.class.getProtectionDomain().getCodeSource().getLocation(),
                GeyserConnection.class.getProtectionDomain().getCodeSource().getLocation()}
                : new URL[]{Path.of(jar).toUri().toURL()};
        try (var loader = new URLClassLoader(urls, getClass().getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith("org.geysermc.")) return super.loadClass(name, resolve);
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) loaded = findClass(name);
                if (resolve) resolveClass(loaded);
                return loaded;
            }
        }) {
            var type = loader.loadClass(GeyserConnection.class.getName());
            var selected = new ArrayList<Integer>();
            var form = send(type, NpcDialog.Screen.MANAGE, selected);
            assertSame(loader, form.getClass().getClassLoader());
            assertFalse(form instanceof SimpleForm);
            var definition = loader.loadClass(SimpleFormDefinition.class.getName());
            var handler = definition.getMethod("handleFormResponse",
                    loader.loadClass("org.geysermc.cumulus.form.Form"), String.class);
            handler.invoke(definition.getMethod("instance").invoke(null), form, "1");
            assertEquals(List.of(1), selected);
        }
    }

    private Object send(Class<?> type, NpcDialog.Screen screen, List<Integer> selected) throws Exception {
        return send(type, screen, selected, ROWS);
    }

    @Test void gridAndStandardFormRouteTheSameSelection() throws Exception {
        var selected = new ArrayList<Integer>();
        var rows = List.of(new NpcDialog.Entry(NpcDialog.Slot.TAB, "販売", () -> {}),
                new NpcDialog.Entry(Component.text("石", NpcDialog.GOLD), Component.empty(),
                        () -> {}, NpcDialog.Slot.ROW, "stone"));
        var form = (SimpleForm) send(Connection.class, NpcDialog.Screen.SALES, selected, rows);
        assertEquals("§0§2§6§b§0§r§6石", form.buttons().getFirst().text());
        assertEquals("textures/blocks/stone", form.buttons().getFirst().image().data());
        assertEquals(BedrockForm.marker(1) + "販売", form.buttons().get(1).text());
        for (var response : List.of("0", "1", "2"))
            SimpleFormDefinition.instance().handleFormResponse(form, response);
        assertEquals(List.of(1, 0, -1), selected);
        assertTrue(((SimpleForm) send(Connection.class, NpcDialog.Screen.MANAGE, selected, rows))
                .title().startsWith(BedrockForm.marker(11)));
    }

    private Object send(Class<?> type, NpcDialog.Screen screen, List<Integer> selected,
                        List<NpcDialog.Entry> rows) throws Exception {
        var sent = new AtomicReference<>();
        var connection = Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            assertEquals("sendForm", method.getName());
            sent.set(args[0]);
            return true;
        });
        assertTrue(BedrockForm.send(type, connection, screen, "一覧", Component.text("所持金 1,000 G"), rows, selected::add));
        return sent.get();
    }
}
