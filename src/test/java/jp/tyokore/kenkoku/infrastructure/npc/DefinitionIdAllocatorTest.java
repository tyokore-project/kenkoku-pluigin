package jp.tyokore.kenkoku.infrastructure.npc;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DefinitionIdAllocatorTest {
    @Test void honorsExplicitIdsAndAllocatesAboveThem() {
        var allocator = new DefinitionIdAllocator(List.of());
        assertEquals(5, allocator.resolve("npc:a", 5));
        assertEquals(6, allocator.resolve("npc:b", null));
    }

    @Test void allocatesFromOneAndIncreases() {
        var allocator = new DefinitionIdAllocator(List.of());
        assertEquals(1, allocator.resolve("npc:a", null));
        assertEquals(2, allocator.resolve("npc:b", null));
    }

    @Test void skipsIdsAlreadyStored() {
        var allocator = new DefinitionIdAllocator(List.of(1, 3));
        assertEquals(4, allocator.resolve("npc:a", null));
    }

    @Test void rejectsExplicitIdsOwnedByAnotherDefinition() {
        var allocator = new DefinitionIdAllocator(List.of());
        allocator.resolve("npc:a", 5);
        assertThrows(IllegalArgumentException.class, () -> allocator.resolve("npc:b", 5));
    }

    @Test void rejectsAnExplicitIdMatchingAnUnownedStoredDefinition() {
        var allocator = new DefinitionIdAllocator(List.of(1, 3));
        assertThrows(IllegalArgumentException.class, () -> allocator.resolve("npc:a", 3));
        assertEquals(4, allocator.resolve("npc:a", null));
    }

    @Test void reloadingTheSameDefinitionKeepsItsId() {
        var allocator = new DefinitionIdAllocator(List.of());
        assertEquals(1, allocator.resolve("npc:a", null));
        assertEquals(1, allocator.resolve("npc:a", null));
        assertEquals(2, allocator.resolve("npc:b", null));
    }

    @Test void explicitIdWinsOnReloadAndTheOldIdStaysReserved() {
        var allocator = new DefinitionIdAllocator(List.of());
        assertEquals(1, allocator.resolve("npc:a", null));
        assertEquals(7, allocator.resolve("npc:a", 7));
        assertEquals(8, allocator.resolve("npc:b", null));
    }

    @Test void rejectsInvalidInput() {
        var allocator = new DefinitionIdAllocator(List.of());
        assertThrows(IllegalArgumentException.class, () -> allocator.resolve(" ", null));
        assertThrows(IllegalArgumentException.class, () -> allocator.resolve("npc:a", 0));
    }

    @Test void restoresSavedAssignments() {
        var first = new DefinitionIdAllocator(List.of());
        assertEquals(1, first.resolve("npc:a", null));
        assertEquals(4, first.resolve("npc:b", 4));

        var second = new DefinitionIdAllocator(first.assignments(), List.of());
        assertEquals(1, second.resolve("npc:a", null));
        assertEquals(4, second.resolve("npc:b", null));
        assertEquals(5, second.resolve("npc:c", null));
    }
}
