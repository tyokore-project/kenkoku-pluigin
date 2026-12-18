package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandCompletionsTest {
    @Test void filtersByCaseInsensitivePrefix() {
        assertEquals(List.of("get", "give"), CommandCompletions.filter(List.of("get", "give", "set"), "G"));
        assertEquals(List.of("get", "give", "set"), CommandCompletions.filter(List.of("get", "give", "set"), ""));
        assertEquals(List.of(), CommandCompletions.filter(List.of("get"), "x"));
    }

    @Test void playersIncludeSelectorsAndNames() {
        var names = List.of("Alice", "Bob");
        assertEquals(List.of("Alice"), CommandCompletions.players(names, "al"));
        assertEquals(List.of("@p", "@a", "@r", "@s"), CommandCompletions.players(names, "@"));
        assertTrue(CommandCompletions.players(names, "").containsAll(List.of("Alice", "@s")));
    }

    @Test void playerIdsFilterUuidStrings() {
        var id = UUID.fromString("3f9c1e2a-0000-4000-8000-000000000001");
        var other = UUID.fromString("11111111-2222-4333-8444-555555555555");
        assertEquals(List.of(id.toString()), CommandCompletions.playerIds(List.of(id, other), "3f"));
        assertEquals(List.of(), CommandCompletions.playerIds(List.of(id), "zzz"));
    }
}
