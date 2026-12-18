package jp.tyokore.kenkoku.infrastructure.item;

import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.EmbeddedCommand;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor.Trigger;
import org.bukkit.Server;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EmbeddedCommandExecutorTest {
    private final Server server = mock(Server.class);
    private final ConsoleCommandSender console = mock(ConsoleCommandSender.class);
    private final Player player = mock(Player.class);
    private final Logger logger = mock(Logger.class);
    private final EmbeddedCommandExecutor executor = new EmbeddedCommandExecutor(server, logger,
            Set.of("give", "say", "broken", "unknown"));

    @Test void runsTheArrayInOrderTargetingTheAcquiringPlayer() {
        when(player.getName()).thenReturn("Alice");
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(eq(console), anyString())).thenReturn(true);

        int failed = executor.execute(player, new EmbeddedCommand(Trigger.ACQUIRE, false,
                List.of("give @s minecraft:diamond", "say @s joined")));

        assertEquals(0, failed);
        InOrder order = inOrder(server);
        order.verify(server).dispatchCommand(console, "give Alice minecraft:diamond");
        order.verify(server).dispatchCommand(console, "say Alice joined");
        verify(player, never()).setOp(true);
        verify(logger).info(argThat((String message) -> message.contains("give")
                && message.contains("2 args") && !message.contains("minecraft:diamond")));
    }

    @Test void normalizesAllowlistEntriesBeforeMatching() {
        when(player.getName()).thenReturn("Alice");
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(eq(console), anyString())).thenReturn(true);
        var normalized = new EmbeddedCommandExecutor(server, logger, Set.of(" /GIVE ", "Say"));

        int failed = normalized.execute(player, new EmbeddedCommand(Trigger.ACQUIRE, false,
                List.of("give @s apple", "Say hello")));

        assertEquals(0, failed);
        verify(server).dispatchCommand(console, "give Alice apple");
        verify(server).dispatchCommand(console, "Say hello");
    }

    @Test void logsCommandNameAndArgumentCountWithoutArgumentValues() {
        when(player.getName()).thenReturn("Alice");
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(eq(console), anyString())).thenReturn(true);
        when(server.dispatchCommand(console, "say token-secret")).thenReturn(false);

        executor.execute(player, new EmbeddedCommand(Trigger.ACQUIRE, false,
                List.of("say hello secret-value", "say token-secret")));

        verify(logger, times(2)).info(argThat((String message) -> !message.contains("secret-value")
                && !message.contains("token-secret")));
        verify(logger).info(argThat((String message) -> message.contains("say") && message.contains("2 args")));
        verify(logger).warning(argThat((String message) -> message.contains("say") && message.contains("1 args")
                && !message.contains("token-secret")));
    }

    @Test void continuesAfterFailuresAndCountsThem() {
        when(player.getName()).thenReturn("Alice");
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(eq(console), anyString())).thenReturn(true);
        when(server.dispatchCommand(console, "broken")).thenThrow(new IllegalStateException("boom"));
        when(server.dispatchCommand(console, "unknown")).thenReturn(false);

        int failed = executor.execute(player, new EmbeddedCommand(Trigger.ACQUIRE, false,
                List.of("broken", "unknown", "say ok")));

        assertEquals(2, failed);
        verify(server).dispatchCommand(console, "say ok");
    }

    @Test void refusesCommandsOutsideTheAllowlist() {
        when(player.getName()).thenReturn("Alice");
        when(server.getConsoleSender()).thenReturn(console);
        when(server.dispatchCommand(console, "say ok")).thenReturn(true);
        var limited = new EmbeddedCommandExecutor(server, logger, Set.of("say"));

        int failed = limited.execute(player, new EmbeddedCommand(Trigger.USE, false,
                List.of("op Alice", "/stop", "say ok")));

        assertEquals(2, failed);
        verify(server, never()).dispatchCommand(any(), contains("op"));
        verify(server, never()).dispatchCommand(any(), contains("stop"));
        verify(server).dispatchCommand(console, "say ok");
        verify(logger, times(2)).warning(contains("not allowed"));
    }
}
