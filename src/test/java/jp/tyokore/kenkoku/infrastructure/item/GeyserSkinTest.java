package jp.tyokore.kenkoku.infrastructure.item;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GeyserSkinTest {
    @Test void readsTheXuidFromTheLookupResponse() {
        assertEquals("2535412345678901",
                GeyserSkin.xuid("{\"success\":true,\"xuid\":\"2535412345678901\"}").orElseThrow());
        assertEquals("2535412345678901", GeyserSkin.xuid("{\"xuid\":2535412345678901}").orElseThrow());
    }

    @Test void returnsNoXuidWhenTheResponseIsMissingOrMalformed() {
        assertTrue(GeyserSkin.xuid("{\"success\":false}").isEmpty());
        assertTrue(GeyserSkin.xuid("not json").isEmpty());
        assertTrue(GeyserSkin.xuid(null).isEmpty());
    }

    @Test void readsTheTextureValueAndSignature() {
        var texture = GeyserSkin.texture("{\"value\":\"dGV4dHVyZQ==\",\"signature\":\"c2ln\"}").orElseThrow();
        assertEquals("dGV4dHVyZQ==", texture.value());
        assertEquals("c2ln", texture.signature());
    }

    @Test void keepsTheTextureWhenTheSignatureIsMissing() {
        var texture = GeyserSkin.texture("{\"value\":\"dGV4dHVyZQ==\"}").orElseThrow();
        assertNull(texture.signature());
    }

    @Test void returnsNoTextureWhenTheValueIsMissing() {
        assertTrue(GeyserSkin.texture("{\"signature\":\"c2ln\"}").isEmpty());
        assertTrue(GeyserSkin.texture("").isEmpty());
    }
}
