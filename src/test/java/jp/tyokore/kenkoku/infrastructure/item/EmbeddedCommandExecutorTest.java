package jp.tyokore.kenkoku.infrastructure.item;

import java.util.List;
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
    private final EmbeddedCommandExecutor executor = new EmbeddedCommandExecutor(server, mock(Logger.class));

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
}
