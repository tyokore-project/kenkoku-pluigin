package jp.tyokore.kenkoku.domain.point;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;

class PointPolicyTest {

    @Test void canPlace_unownedReturnsTrue() {
        assertTrue(PointPolicy.canPlace(1, null));
        assertFalse(PointPolicy.canPlace(null, 1));
        assertTrue(PointPolicy.canPlace(null, null));
    }

    @Test void canPlace_sameCountryReturnsTrue() {
        assertTrue(PointPolicy.canPlace(1, 1));
        assertTrue(PointPolicy.canPlace(2, 2));
    }

    @Test void canPlace_differentCountryReturnsFalse() {
        assertFalse(PointPolicy.canPlace(1, 2));
        assertFalse(PointPolicy.canPlace(3, 1));
    }

    @Test void tooClose_sameWorldDifferentDimensionReturnsFalse() {
        var a = new TeleportPoint("a", "world", "minecraft:overworld", 10, 64, 10, 0, 0, null);
        var b = new TeleportPoint("b", "world", "minecraft:the_nether", 10, 64, 10, 0, 0, null);
        assertFalse(PointPolicy.tooClose(a, b));
    }

    @Test void tooClose_farApartReturnsFalse() {
        var a = new TeleportPoint("a", "world", "minecraft:overworld", 0, 64, 0, 0, 0, null);
        var b = new TeleportPoint("b", "world", "minecraft:overworld", 100, 64, 100, 0, 0, null);
        assertFalse(PointPolicy.tooClose(a, b));
    }

    @Test void tooClose_closeTogetherReturnsTrue() {
        var a = new TeleportPoint("a", "world", "minecraft:overworld", 10, 64, 10, 0, 0, null);
        var b = new TeleportPoint("b", "world", "minecraft:overworld", 10, 64, 11, 0, 0, null);
        assertTrue(PointPolicy.tooClose(a, b));
    }

    @Test void tooClose_sameCoordinatesReturnsTrue() {
        var p = new TeleportPoint("spawn", "world", "minecraft:overworld", 10, 64, 10, 0, 0, null);
        assertTrue(PointPolicy.tooClose(p, p));
    }

    @Test void owns_bothNullReturnsFalse() {
        assertFalse(PointPolicy.owns(null, null));
    }

    @Test void owns_actorNullReturnsFalse() {
        var owner = UUID.randomUUID();
        assertFalse(PointPolicy.owns(null, owner));
    }

    @Test void owns_ownerNullReturnsFalse() {
        var actor = UUID.randomUUID();
        assertFalse(PointPolicy.owns(actor, null));
    }

    @Test void owns_sameUuidReturnsTrue() {
        var uuid = UUID.randomUUID();
        assertTrue(PointPolicy.owns(uuid, uuid));
    }

    @Test void owns_differentUuidReturnsFalse() {
        assertFalse(PointPolicy.owns(UUID.randomUUID(), UUID.randomUUID()));
    }
}