package jp.tyokore.kenkoku.infrastructure.item;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * Builds player heads for GUIs. Java players resolve through the server's
 * player profile. Bedrock (Geyser) skins come from the Geyser API: the first
 * render shows the plain head and starts a background lookup, and the cached
 * skin is applied on later renders. Failed lookups are cached briefly too, so
 * a broken API is not retried for every slot.
 */
public final class PlayerHeadFactory {
    private static final String XUID_URL = "https://api.geysermc.org/v2/xbox/xuid/";
    private static final String SKIN_URL = "https://api.geysermc.org/v2/skin/";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final long SKIN_TTL_MILLIS = 60L * 60 * 1000;
    private static final long MISS_TTL_MILLIS = 10L * 60 * 1000;

    private record Cached(GeyserSkin.Texture texture, long expiresAt) {}

    private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> FETCHING = ConcurrentHashMap.newKeySet();
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    private PlayerHeadFactory() {}

    /** A head of the named player or UUID string, with a fallback name when no skin is known. */
    public static ItemStack head(String player) {
        OfflinePlayer owner = owner(player);
        String name = owner.getName() != null ? owner.getName() : player;
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) item.getItemMeta();
        PlayerProfile profile = Bukkit.createProfile(owner.getUniqueId(), name);
        long now = System.currentTimeMillis();
        GeyserSkin.Texture texture = cached(name, now);
        if (texture != null) {
            profile.setProperty(new ProfileProperty("textures", texture.value(), texture.signature()));
        } else if (!recent(name, now)) {
            fetch(name);
        }
        meta.setPlayerProfile(profile);
        meta.displayName(Component.text(name));
        item.setItemMeta(meta);
        return item;
    }

    static OfflinePlayer owner(String player) {
        try {
            return Bukkit.getOfflinePlayer(UUID.fromString(player));
        } catch (IllegalArgumentException e) {
            return Bukkit.getOfflinePlayer(player);
        }
    }

    static GeyserSkin.Texture cached(String name, long now) {
        Cached entry = CACHE.get(key(name));
        return entry == null || entry.expiresAt() <= now ? null : entry.texture();
    }

    static boolean recent(String name, long now) {
        Cached entry = CACHE.get(key(name));
        return entry != null && entry.expiresAt() > now;
    }

    static void remember(String name, GeyserSkin.Texture texture, long now) {
        CACHE.put(key(name), new Cached(texture, now + SKIN_TTL_MILLIS));
    }

    static void rememberMiss(String name, long now) {
        CACHE.put(key(name), new Cached(null, now + MISS_TTL_MILLIS));
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private static void fetch(String name) {
        String key = key(name);
        if (!FETCHING.add(key)) return;
        CompletableFuture.runAsync(() -> {
            try {
                lookup(name);
            } finally {
                FETCHING.remove(key);
            }
        });
    }

    private static void lookup(String name) {
        long now = System.currentTimeMillis();
        try {
            String xuid = GeyserSkin.xuid(get(XUID_URL + encode(name))).orElse(null);
            if (xuid == null && name.startsWith(".")) {
                // Geyser prefixes Bedrock names on the Java side; the API knows the bare gamertag.
                xuid = GeyserSkin.xuid(get(XUID_URL + encode(name.substring(1)))).orElse(null);
            }
            GeyserSkin.Texture texture = xuid == null ? null
                    : GeyserSkin.texture(get(SKIN_URL + xuid)).orElse(null);
            if (texture == null) {
                rememberMiss(name, now);
            } else {
                remember(name, texture, now);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            rememberMiss(name, now);
        } catch (IOException | RuntimeException e) {
            rememberMiss(name, now);
        }
    }

    private static String get(String url) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(TIMEOUT).GET().build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode() == 200 ? response.body() : "";
    }

    private static String encode(String name) {
        return URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
