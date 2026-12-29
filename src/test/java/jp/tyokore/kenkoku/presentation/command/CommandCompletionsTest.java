package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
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
        assertEquals(List.of("@p", "@s"), CommandCompletions.players(names, "@"));
        assertTrue(CommandCompletions.players(names, "").containsAll(List.of("Alice", "@s")));
    }

}
