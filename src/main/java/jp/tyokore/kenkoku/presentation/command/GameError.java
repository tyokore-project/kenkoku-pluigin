package jp.tyokore.kenkoku.presentation.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/** Player-facing failures. Keep success, empty results and server logs separate. */
public final class GameError {
    private GameError() {}

    public static String format(String reason) {
        if (reason == null) reason = "";
        String text = reason.replaceAll("§[0-9a-fk-orxA-FK-ORX]", "").replaceAll("[\\r\\n]+", " ").strip();
        if (text.isBlank()) text = "処理に失敗しました。";
        if (!text.endsWith("。")) text += "。";
        return "§c[エラー] §f" + text;
    }

    public static String usage(String syntax) {
        return "§e[使い方] §f" + syntax;
    }

    public static Component component(String reason) {
        return LegacyComponentSerializer.legacySection().deserialize(format(reason));
    }
}
