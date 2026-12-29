package jp.tyokore.kenkoku.infrastructure.item;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal reader for the Geyser skin API responses. The API returns plain JSON;
 * only two flat fields are needed, so a full JSON parser is not pulled in.
 */
public final class GeyserSkin {
    /** The {@code textures} profile property. A missing signature is allowed. */
    public record Texture(String value, String signature) {}

    private static final Pattern XUID = Pattern.compile("\"xuid\"\\s*:\\s*\"?(\\d+)\"?");
    private static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern SIGNATURE = Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]*)\"");

    private GeyserSkin() {}

    /** Extracts the Xbox user ID from the {@code /v2/xbox/xuid/} response. */
    public static Optional<String> xuid(String json) {
        return field(XUID, json);
    }

    /** Extracts the textures property from the {@code /v2/skin/} response. */
    public static Optional<Texture> texture(String json) {
        return field(VALUE, json)
                .map(value -> new Texture(value, field(SIGNATURE, json).orElse(null)));
    }

    private static Optional<String> field(Pattern pattern, String json) {
        if (json == null || json.isBlank()) return Optional.empty();
        Matcher matcher = pattern.matcher(json);
        if (!matcher.find()) return Optional.empty();
        String value = matcher.group(1);
        return value.isBlank() ? Optional.empty() : Optional.of(value);
    }
}
