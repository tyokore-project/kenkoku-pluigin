package jp.tyokore.kenkoku.infrastructure.todo;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Blocking reader for one Discord guild forum. Call only off the main thread.
 * The token is never logged or included in exception messages.
 */
public final class DiscordForumReader {
    public record ThreadSummary(String id, String title) {
    }

    public static final class ReadException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        ReadException(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    interface Fetcher {
        Reply get(HttpRequest request) throws IOException, InterruptedException;

        record Reply(int statusCode, String body) {
        }
    }

    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final String API_BASE = "https://discord.com/api/v10";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final String token;
    private final String guildId;
    private final String forumId;
    private final Fetcher fetcher;

    public DiscordForumReader(String token, String guildId, String forumId) {
        this(token, guildId, forumId, httpFetcher());
    }

    DiscordForumReader(String token, String guildId, String forumId, Fetcher fetcher) {
        this.token = requireToken(token);
        this.guildId = requireSnowflake(guildId, "guildId");
        this.forumId = requireSnowflake(forumId, "forumId");
        this.fetcher = Objects.requireNonNull(fetcher, "fetcher");
    }

    private static Fetcher httpFetcher() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        return request -> {
            HttpResponse<String> response = client.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Fetcher.Reply(response.statusCode(), response.body());
        };
    }

    /** Fetches active public threads of the forum, in API order. Bodies are not fetched. */
    public List<ThreadSummary> readThreads() {
        String authorization = "Bot " + token;
        JsonObject channel = fetchJson(URI.create(API_BASE + "/channels/" + forumId), authorization);
        validateForum(channel);

        JsonObject threads = fetchJson(
                URI.create(API_BASE + "/guilds/" + guildId + "/threads/active"), authorization);
        JsonElement listElement = threads.get("threads");
        if (listElement == null || !listElement.isJsonArray()) throw fail();

        List<ThreadSummary> result = new ArrayList<>();
        for (JsonElement element : listElement.getAsJsonArray()) {
            JsonObject thread = asObject(element);
            Integer type = optionalInt(thread, "type");
            String threadGuildId = optionalString(thread, "guild_id");
            String parentId = optionalString(thread, "parent_id");
            if (!Integer.valueOf(11).equals(type)
                    || !guildId.equals(threadGuildId)
                    || !forumId.equals(parentId)) {
                continue;
            }
            JsonObject metadata = asObject(thread.get("thread_metadata"));
            JsonElement archived = metadata.get("archived");
            if (archived == null || !archived.isJsonPrimitive()
                    || !archived.getAsJsonPrimitive().isBoolean()) {
                throw fail();
            }
            if (archived.getAsBoolean()) continue;

            String id = requiredString(thread, "id");
            String title = requiredString(thread, "name");
            if (!isSnowflake(id) || title.isBlank()) throw fail();
            result.add(new ThreadSummary(id, title));
        }
        return List.copyOf(result);
    }

    private void validateForum(JsonObject channel) {
        Integer type = optionalInt(channel, "type");
        if (!forumId.equals(requiredString(channel, "id"))
                || !guildId.equals(requiredString(channel, "guild_id"))
                || !Integer.valueOf(15).equals(type)) {
            throw fail();
        }
    }

    private JsonObject fetchJson(URI uri, String authorization) {
        Fetcher.Reply reply;
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(REQUEST_TIMEOUT)
                    .header("Authorization", authorization)
                    .header("Accept", "application/json")
                    .header("User-Agent", "DiscordBot (https://github.com/tyokore-project/kenkoku-pluigin, 1.0.0)")
                    .GET()
                    .build();
            reply = fetcher.get(request);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw fail();
        } catch (IOException | RuntimeException e) {
            throw fail();
        }
        if (reply == null) throw fail();
        if (reply.statusCode() != 200) {
            throw new ReadException("Discord forum read failed (status " + reply.statusCode() + ")");
        }
        if (reply.body() == null) throw fail();
        try {
            return asObject(JSON.fromJson(reply.body(), JsonElement.class));
        } catch (RuntimeException e) {
            throw fail();
        }
    }

    private static JsonObject asObject(JsonElement element) {
        if (element == null || !element.isJsonObject()) throw fail();
        return element.getAsJsonObject();
    }

    private static String requiredString(JsonObject object, String field) {
        String value = optionalString(object, field);
        if (value == null) throw fail();
        return value;
    }

    private static String optionalString(JsonObject object, String field) {
        JsonElement element = object.get(field);
        if (element == null || element.isJsonNull()) return null;
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) throw fail();
        return element.getAsString();
    }

    private static Integer optionalInt(JsonObject object, String field) {
        JsonElement element = object.get(field);
        if (element == null || element.isJsonNull()) return null;
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) throw fail();
        try {
            return element.getAsJsonPrimitive().getAsBigDecimal().intValueExact();
        } catch (ArithmeticException e) {
            throw fail();
        }
    }

    private static ReadException fail() {
        return new ReadException("Discord forum read failed");
    }

    private static String requireToken(String token) {
        if (token == null || token.isBlank()
                || token.chars().anyMatch(Character::isWhitespace)
                || token.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("token must be a non-blank string without whitespace");
        }
        return token;
    }

    private static String requireSnowflake(String value, String label) {
        if (!isSnowflake(value)) {
            throw new IllegalArgumentException(label + " must be a numeric snowflake");
        }
        return value;
    }

    private static boolean isSnowflake(String value) {
        if (value == null || !value.matches("[1-9][0-9]{0,19}")) return false;
        try {
            Long.parseUnsignedLong(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
