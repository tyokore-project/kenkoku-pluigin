package jp.tyokore.kenkoku.infrastructure.todo;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import jp.tyokore.kenkoku.infrastructure.todo.DiscordForumReader.Fetcher;
import jp.tyokore.kenkoku.infrastructure.todo.DiscordForumReader.Fetcher.Reply;
import jp.tyokore.kenkoku.infrastructure.todo.DiscordForumReader.ReadException;
import jp.tyokore.kenkoku.infrastructure.todo.DiscordForumReader.ThreadSummary;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiscordForumReaderTest {
    private static final String TOKEN = "test-token";
    private static final String GUILD = "111111111111111111";
    private static final String FORUM = "222222222222222222";
    private static final String OTHER_GUILD = "999999999999999999";
    private static final String OTHER_FORUM = "888888888888888888";

    private static final class StubFetcher implements Fetcher {
        private final Queue<Reply> replies = new ArrayDeque<>();
        private final List<URI> uris = new ArrayList<>();
        private final List<String> authorizations = new ArrayList<>();

        StubFetcher(Reply... replies) {
            this.replies.addAll(List.of(replies));
        }

        @Override
        public Reply get(HttpRequest request) {
            assertEquals("GET", request.method());
            assertTrue(request.timeout().isPresent());
            assertTrue(request.headers().firstValue("User-Agent").orElseThrow().startsWith("DiscordBot ("));
            uris.add(request.uri());
            authorizations.add(request.headers().firstValue("Authorization").orElseThrow());
            return replies.remove();
        }
    }

    private static String forumJson() {
        return "{\"id\":\"" + FORUM + "\",\"type\":15,\"guild_id\":\"" + GUILD + "\"}";
    }

    private static String threadJson(String id, int type, String guildId, String parentId,
            String name, boolean archived) {
        return "{\"id\":\"" + id + "\",\"type\":" + type
                + ",\"guild_id\":\"" + guildId + "\",\"parent_id\":\"" + parentId
                + "\",\"name\":\"" + name + "\""
                + ",\"thread_metadata\":{\"archived\":" + archived + ",\"locked\":false}}";
    }

    private static DiscordForumReader reader(StubFetcher fetcher) {
        return new DiscordForumReader(TOKEN, GUILD, FORUM, fetcher);
    }

    @Test
    void filtersMixedThreadsKeepsApiOrderAndJapaneseTitles() {
        String threads = "{\"threads\":["
                + threadJson("333333333333333333", 11, GUILD, FORUM, "最初の件名", false) + ","
                + threadJson("444444444444444444", 11, GUILD, OTHER_FORUM, "他フォーラム", false) + ","
                + threadJson("555555555555555555", 11, GUILD, FORUM, "保存済み", true) + ","
                + threadJson("666666666666666666", 12, GUILD, FORUM, "非公開", false) + ","
                + threadJson("777777777777777777", 10, GUILD, FORUM, "ニュース", false) + ","
                + threadJson("121212121212121212", 11, OTHER_GUILD, FORUM, "他サーバー", false) + ","
                + threadJson("343434343434343434", 11, GUILD, FORUM, "Second topic", false)
                + "],\"has_more\":false}";
        StubFetcher fetcher = new StubFetcher(new Reply(200, forumJson()), new Reply(200, threads));

        List<ThreadSummary> result = reader(fetcher).readThreads();

        assertEquals(List.of(
                new ThreadSummary("333333333333333333", "最初の件名"),
                new ThreadSummary("343434343434343434", "Second topic")), result);
        assertEquals(List.of(
                URI.create("https://discord.com/api/v10/channels/" + FORUM),
                URI.create("https://discord.com/api/v10/guilds/" + GUILD + "/threads/active")),
                fetcher.uris);
        assertEquals(List.of("Bot " + TOKEN, "Bot " + TOKEN), fetcher.authorizations);
        assertThrows(UnsupportedOperationException.class,
                () -> result.add(new ThreadSummary("999999999999999999", "x")));
    }

    @Test
    void emptyThreadsReturnsImmutableEmptyList() {
        StubFetcher fetcher = new StubFetcher(
                new Reply(200, forumJson()), new Reply(200, "{\"threads\":[]}"));

        List<ThreadSummary> result = reader(fetcher).readThreads();

        assertTrue(result.isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> result.add(new ThreadSummary("999999999999999999", "x")));
    }

    @Test
    void wrongForumIsRejectedBeforeThreadsFetch() {
        assertForumRejected("{\"id\":\"" + OTHER_FORUM + "\",\"type\":15,\"guild_id\":\"" + GUILD + "\"}");
        assertForumRejected("{\"id\":\"" + FORUM + "\",\"type\":0,\"guild_id\":\"" + GUILD + "\"}");
        assertForumRejected("{\"id\":\"" + FORUM + "\",\"type\":15,\"guild_id\":\"" + OTHER_GUILD + "\"}");
        assertForumRejected("{\"id\":\"" + FORUM + "\",\"type\":15}");
        assertForumRejected("{\"id\":\"" + FORUM + "\",\"type\":\"15\",\"guild_id\":\"" + GUILD + "\"}");
    }

    private static void assertForumRejected(String channelJson) {
        StubFetcher fetcher = new StubFetcher(new Reply(200, channelJson));
        assertThrows(ReadException.class, () -> reader(fetcher).readThreads());
        assertEquals(1, fetcher.uris.size());
    }

    @Test
    void non200Including429FailsWithoutRetryOrLeaks() {
        StubFetcher rateLimited = new StubFetcher(new Reply(429, "{\"message\":\"SECRET_BODY\"}"));
        ReadException rejected = assertThrows(ReadException.class,
                () -> reader(rateLimited).readThreads());
        assertEquals(1, rateLimited.uris.size());
        assertFalse(rejected.getMessage().contains("SECRET_BODY"));
        assertFalse(rejected.getMessage().contains(TOKEN));
        assertNull(rejected.getCause());

        StubFetcher serverError = new StubFetcher(
                new Reply(200, forumJson()), new Reply(500, "{\"message\":\"SECRET_BODY\"}"));
        ReadException threadsRejected = assertThrows(ReadException.class,
                () -> reader(serverError).readThreads());
        assertEquals(2, serverError.uris.size());
        assertFalse(threadsRejected.getMessage().contains("SECRET_BODY"));
        assertFalse(threadsRejected.getMessage().contains(TOKEN));
    }

    @Test
    void malformedResponsesFailClosed() {
        assertBadThreads("not json");
        assertBadThreads("{threads:[]}");
        assertBadThreads("{");
        assertBadThreads("{}");
        assertBadThreads("{\"threads\":{}}");
        assertBadThreads("{\"threads\":[123]}");
        // Matching thread without thread_metadata.
        assertBadThreads("{\"threads\":[{\"id\":\"333333333333333333\",\"type\":11,"
                + "\"guild_id\":\"" + GUILD + "\",\"parent_id\":\"" + FORUM + "\",\"name\":\"件名\"}]}");
        // Matching thread with archived as a string.
        assertBadThreads("{\"threads\":[{\"id\":\"333333333333333333\",\"type\":11,"
                + "\"guild_id\":\"" + GUILD + "\",\"parent_id\":\"" + FORUM + "\",\"name\":\"件名\","
                + "\"thread_metadata\":{\"archived\":\"false\"}}]}");
        // Matching thread with blank title and with invalid id.
        assertBadThreads("{\"threads\":[" + threadJson("333333333333333333", 11, GUILD, FORUM, "", false) + "]}");
        assertBadThreads("{\"threads\":[" + threadJson("abc", 11, GUILD, FORUM, "件名", false) + "]}");
        // Malformed forum JSON and null body.
        StubFetcher badForum = new StubFetcher(new Reply(200, "not json"));
        assertThrows(ReadException.class, () -> reader(badForum).readThreads());
        StubFetcher nullBody = new StubFetcher(new Reply(200, null));
        assertThrows(ReadException.class, () -> reader(nullBody).readThreads());
    }

    private static void assertBadThreads(String threadsJson) {
        StubFetcher fetcher = new StubFetcher(new Reply(200, forumJson()), new Reply(200, threadsJson));
        assertThrows(ReadException.class, () -> reader(fetcher).readThreads());
    }

    @Test
    void transportFailuresDoNotLeakSecrets() {
        DiscordForumReader ioReader = new DiscordForumReader(TOKEN, GUILD, FORUM,
                request -> { throw new IOException(TOKEN); });
        ReadException ioFailure = assertThrows(ReadException.class, ioReader::readThreads);
        assertFalse(ioFailure.getMessage().contains(TOKEN));
        assertNull(ioFailure.getCause());

        DiscordForumReader interruptedReader = new DiscordForumReader(TOKEN, GUILD, FORUM,
                request -> { throw new InterruptedException(TOKEN); });
        ReadException interrupted = assertThrows(ReadException.class, interruptedReader::readThreads);
        assertFalse(interrupted.getMessage().contains(TOKEN));
        assertTrue(Thread.interrupted());
    }

    @Test
    void constructorValidatesTokenAndSnowflakesStrictly() {
        assertNotNull(new DiscordForumReader(TOKEN, GUILD, FORUM));

        String secretToken = "SECRET TOKEN";
        IllegalArgumentException tokenFailure = assertThrows(IllegalArgumentException.class,
                () -> new DiscordForumReader(secretToken, GUILD, FORUM));
        assertFalse(tokenFailure.getMessage().contains(secretToken));
        assertThrows(IllegalArgumentException.class, () -> new DiscordForumReader(null, GUILD, FORUM));
        assertThrows(IllegalArgumentException.class, () -> new DiscordForumReader(" ", GUILD, FORUM));
        assertThrows(IllegalArgumentException.class, () -> new DiscordForumReader("a\tb", GUILD, FORUM));

        for (String bad : new String[] {null, "", " ", "12a", "-1", "+1", "0", "01",
                "99999999999999999999", "１２３"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new DiscordForumReader(TOKEN, bad, FORUM));
            assertThrows(IllegalArgumentException.class,
                    () -> new DiscordForumReader(TOKEN, GUILD, bad));
        }
    }
}
