package jp.tyokore.kenkoku.infrastructure.item;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerHeadFactoryTest {
    @Test void cachesASkinUntilItExpires() {
        var texture = new GeyserSkin.Texture("value", "signature");
        PlayerHeadFactory.remember("CacheSkinTest", texture, 1_000);

        assertSame(texture, PlayerHeadFactory.cached("cacheskintest", 1_001));
        assertNull(PlayerHeadFactory.cached("cacheskintest", 1_000 + 24 * 60 * 60 * 1000L));
    }

    @Test void cachesAMissSoTheApiIsNotHitAgainImmediately() {
        PlayerHeadFactory.rememberMiss("CacheMissTest", 1_000);

        assertNull(PlayerHeadFactory.cached("cachemisstest", 1_001));
        assertTrue(PlayerHeadFactory.recent("cachemisstest", 1_001));
        assertFalse(PlayerHeadFactory.recent("cachemisstest", 1_000 + 60 * 60 * 1000L));
    }

    @Test void anExpiredEntryIsNoLongerRecent() {
        PlayerHeadFactory.remember("CacheExpiryTest", new GeyserSkin.Texture("value", null), 1_000);

        assertTrue(PlayerHeadFactory.recent("cacheexpirytest", 1_001));
        assertFalse(PlayerHeadFactory.recent("cacheexpirytest", 1_000 + 24 * 60 * 60 * 1000L));
    }
}
