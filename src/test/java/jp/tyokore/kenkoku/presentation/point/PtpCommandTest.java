package jp.tyokore.kenkoku.presentation.point;

import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PtpCommandTest {
    private final CommandSender sender = mock(CommandSender.class);

    @Test void acceptsASelectorMatchingExactlyOnePlayer() {
        Player only = mock(Player.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(only));

            assertSame(only, PtpCommand.resolveTarget(sender, "@a"));
        }
    }

    @Test void filtersNonPlayersOutOfASelector() {
        Player only = mock(Player.class);
        Entity notAPlayer = mock(Entity.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@e")).thenReturn(List.of(notAPlayer, only));

            assertSame(only, PtpCommand.resolveTarget(sender, "@e"));
        }
    }

    @Test void rejectsASelectorMatchingNoPlayer() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of());

            var error = assertThrows(IllegalArgumentException.class,
                    () -> PtpCommand.resolveTarget(sender, "@a"));
            assertTrue(error.getMessage().contains("@a"), error.getMessage());
        }
    }

    @Test void rejectsASelectorMatchingSeveralPlayers() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a"))
                    .thenReturn(List.of(mock(Player.class), mock(Player.class)));

            var error = assertThrows(IllegalArgumentException.class,
                    () -> PtpCommand.resolveTarget(sender, "@a"));
            assertTrue(error.getMessage().contains("1人"), error.getMessage());
        }
    }

    @Test void resolvesAPlayerName() {
        Player named = mock(Player.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Bob")).thenReturn(named);

            assertSame(named, PtpCommand.resolveTarget(sender, "Bob"));
        }
    }

    @Test void rejectsAnUnknownPlayerName() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Ghost")).thenReturn(null);

            assertThrows(IllegalArgumentException.class, () -> PtpCommand.resolveTarget(sender, "Ghost"));
        }
    }
}
