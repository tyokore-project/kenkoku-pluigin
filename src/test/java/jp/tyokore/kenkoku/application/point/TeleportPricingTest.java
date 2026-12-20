package jp.tyokore.kenkoku.application.point;

import org.bukkit.Location;
import org.bukkit.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TeleportPricingTest {
    private final World world = mock(World.class);

    @Test void addsThePerBlockRateToTheBase() {
        var pricing = new TeleportPricing(1000, 1, 0, 1_000_000);

        assertEquals(1005, pricing.fee(new Location(world, 0, 0, 0), new Location(world, 3, 4, 0)));
    }

    @Test void keepsAFlatFeeWhenTheRateIsZero() {
        var pricing = new TeleportPricing(1000, 0, 0, 1_000_000);

        assertEquals(1000, pricing.fee(new Location(world, 0, 0, 0), new Location(world, 100, 0, 0)));
    }

    @Test void clampsToTheBounds() {
        assertEquals(1002, new TeleportPricing(1000, 1, 0, 1002)
                .fee(new Location(world, 0, 0, 0), new Location(world, 100, 0, 0)));
        assertEquals(2000, new TeleportPricing(1000, 1, 2000, 1_000_000)
                .fee(new Location(world, 0, 0, 0), new Location(world, 1, 0, 0)));
    }

    @Test void usesTheBaseWithoutAMeaningfulDistance() {
        var pricing = new TeleportPricing(1000, 5, 0, 1_000_000);
        var other = mock(World.class);

        assertEquals(1000, pricing.fee(null, new Location(world, 0, 0, 0)));
        assertEquals(1000, pricing.fee(new Location(world, 0, 0, 0), new Location(other, 100, 0, 0)));
    }

    @Test void chargesTheBaseWhenDistancePricingIsOff() {
        var pricing = new TeleportPricing(1000, 5, 0, 1_000_000);

        assertEquals(1000, pricing.fee(new Location(world, 0, 0, 0), new Location(world, 100, 0, 0), false));
    }

    @Test void capsBeforeRoundingCanOverflow() {
        var pricing = new TeleportPricing(1000, Long.MAX_VALUE, 0, 5000);

        assertEquals(5000, pricing.fee(new Location(world, 0, 0, 0), new Location(world, 100, 0, 0)));
    }

    @Test void rejectsInvalidBounds() {
        assertThrows(IllegalArgumentException.class, () -> new TeleportPricing(-1, 0, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> new TeleportPricing(0, 0, 10, 5));
    }
}
