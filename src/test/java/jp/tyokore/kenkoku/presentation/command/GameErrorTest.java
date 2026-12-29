package jp.tyokore.kenkoku.presentation.command;

import java.nio.file.Files;
import java.nio.file.Path;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GameErrorTest {
    @Test void oneLineWithFixedLabelAndWhiteBody() {
        assertEquals("§c[エラー] §f残高が不足しています。", GameError.format("残高が不足しています。"));
        assertEquals("§c[エラー] §f対象 不明。", GameError.format("対象\r\n§a不明"));
        assertEquals("§c[エラー] §f処理に失敗しました。", GameError.format(null));
        assertEquals("§c[エラー] §f権限がありません。",
                LegacyComponentSerializer.legacySection().serialize(GameError.component("権限がありません。")));
        assertEquals("§e[使い方] §f/ptlist [半径]", GameError.usage("/ptlist [半径]"));
    }

    @Test void commandMetadataAndScriptsUseTheSameLabels() throws Exception {
        var metadata = Files.readAllLines(Path.of("src/main/resources/plugin.yml"));
        for (var line : metadata) {
            if (line.contains("usage: ")) assertTrue(line.startsWith("    usage: §e[使い方] §f/"), line);
            if (line.contains("permission-message: ")) assertEquals("    permission-message: " + GameError.format("権限がありません。"), line);
        }
        for (var name : java.util.List.of("country", "points", "trade")) {
            var script = Files.readString(Path.of("skript/kenkoku-" + name + ".sk"));
            assertTrue(script.contains("send \"&c[エラー] &f"));
            if (name.equals("trade")) {
                assertTrue(script.contains("&c[エラー] &fこの取引は表示できなくなりました。"));
                assertTrue(script.contains("&e表示できる取引がありません。"));
            }
            if (!name.equals("trade")) assertTrue(script.contains("send \"&e[使い方] &f/kenkoku-" + name));
            for (var line : script.lines().toList()) {
                if (line.contains("send \"&c")) assertTrue(line.contains("send \"&c[エラー] &f"), line);
            }
        }
    }
}
