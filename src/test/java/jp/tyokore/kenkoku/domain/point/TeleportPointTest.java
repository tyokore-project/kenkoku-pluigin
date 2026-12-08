package jp.tyokore.kenkoku.domain.point;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TeleportPointTest {
    @Test void distinguishesWorldsAndDimensionsAtTheSameCoordinates() {
        var overworld = new TeleportPoint("spawn", "world", "minecraft:overworld", 10, 64, 10, 0, 0, null);
        var nether = new TeleportPoint("spawn", "world_nether", "minecraft:the_nether", 10, 64, 10, 0, 0, null);
        var otherWorld = new TeleportPoint("spawn", "resource", "minecraft:overworld", 10, 64, 10, 0, 0, null);

        assertNotEquals(overworld, nether);
        assertNotEquals(overworld, otherWorld);
        assertTrue(overworld.in("world", "minecraft:overworld"));
        assertFalse(overworld.in("resource", "minecraft:overworld"));
        assertFalse(overworld.in("world", "minecraft:the_nether"));
    }

    @Test void allowsNoCountryAndValidatesFields() {
        assertNull(new TeleportPoint("a", "w", "minecraft:overworld", 0, 0, 0, 0, 0, null).countryId());
        assertEquals(3, new TeleportPoint("a", "w", "minecraft:overworld", 0, 0, 0, 0, 0, 3).countryId());
        assertThrows(IllegalArgumentException.class,
                () -> new TeleportPoint(" ", "w", "minecraft:overworld", 0, 0, 0, 0, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new TeleportPoint("a", "", "minecraft:overworld", 0, 0, 0, 0, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new TeleportPoint("a", "w", "overworld", 0, 0, 0, 0, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new TeleportPoint("a", "w", "minecraft:overworld", Double.NaN, 0, 0, 0, 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> new TeleportPoint("a", "w", "minecraft:overworld", 0, 0, 0, 0, 0, 0));
    }
}
