package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PlayerTargetsTest {
    private static final UUID ALICE_ID = UUID.fromString("3f9c1e2a-0000-4000-8000-000000000001");
    private static final UUID CAROL_ID = UUID.fromString("3f9c1e2a-0000-4000-8000-000000000003");

    private final CommandSender sender = mock(CommandSender.class);

    private static Player player(String name, UUID id) {
        var player = mock(Player.class);
        when(player.getName()).thenReturn(name);
        when(player.getUniqueId()).thenReturn(id);
        return player;
    }

    @Test void onlineResolvesExactName() {
        var alice = player("Alice", ALICE_ID);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            assertSame(alice, PlayerTargets.online(sender, "Alice"));
        }
    }

    @Test void onlineResolvesSingleSelectorAndFiltersNonPlayers() {
        var alice = player("Alice", ALICE_ID);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@e")).thenReturn(List.of(mock(Entity.class), alice));
            assertSame(alice, PlayerTargets.online(sender, "@e"));
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
            assertSame(alice, PlayerTargets.online(sender, "@p"));
        }
    }

    @Test void onlineRejectsSelectorMatchingNoPlayer() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of());
            var error = assertThrows(IllegalArgumentException.class, () -> PlayerTargets.online(sender, "@a"));
            assertTrue(error.getMessage().contains("見つかりません") && error.getMessage().contains("@a"), error.getMessage());
        }
    }

    @Test void onlineRejectsSelectorMatchingSeveralPlayers() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            var first = player("Alice", ALICE_ID);
            var second = player("Bob", CAROL_ID);
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(first, second));
            var error = assertThrows(IllegalArgumentException.class, () -> PlayerTargets.online(sender, "@a"));
            assertTrue(error.getMessage().contains("1人だけ") && error.getMessage().contains("@a"), error.getMessage());
        }
    }

    @Test void onlineResolvesUuidStringOnlyWhenOnline() {
        var alice = player("Alice", ALICE_ID);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact(ALICE_ID.toString())).thenReturn(null);
            bukkit.when(() -> Bukkit.getPlayer(ALICE_ID)).thenReturn(alice);
            assertSame(alice, PlayerTargets.online(sender, ALICE_ID.toString()));

            bukkit.when(() -> Bukkit.getPlayer(CAROL_ID)).thenReturn(null);
            assertThrows(IllegalArgumentException.class, () -> PlayerTargets.online(sender, CAROL_ID.toString()));
        }
    }

    @Test void onlineRejectsUnknownName() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Ghost")).thenReturn(null);
            var error = assertThrows(IllegalArgumentException.class, () -> PlayerTargets.online(sender, "Ghost"));
            assertTrue(error.getMessage().contains("見つかりません") && error.getMessage().contains("Ghost"), error.getMessage());
        }
    }

    @Test void onlineWrapsConsoleSelectorFailure() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@s"))
                    .thenThrow(new IllegalArgumentException("Selector @s requires a player sender"));
            var error = assertThrows(IllegalArgumentException.class, () -> PlayerTargets.online(sender, "@s"));
            assertTrue(error.getMessage().contains("@s"), error.getMessage());
            assertFalse(error.getMessage().contains("requires a player"), error.getMessage());
        }
    }

    @Test void uuidResolvesUuidStringWithoutOnlinePlayer() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            assertEquals(ALICE_ID, PlayerTargets.uuid(sender, ALICE_ID.toString()));
        }
    }

    @Test void uuidResolvesSelectorAndOnlineName() {
        var alice = player("Alice", ALICE_ID);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
            assertEquals(ALICE_ID, PlayerTargets.uuid(sender, "@p"));

            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            assertEquals(ALICE_ID, PlayerTargets.uuid(sender, "Alice"));
        }
    }

    @Test void uuidRejectsSelectorMatchingSeveralPlayers() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            var first = player("Alice", ALICE_ID);
            var second = player("Bob", CAROL_ID);
            bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(first, second));
            assertThrows(IllegalArgumentException.class, () -> PlayerTargets.uuid(sender, "@a"));
        }
    }

    @Test void uuidResolvesOfflinePlayerWhoHasPlayedBefore() {
        var carol = mock(OfflinePlayer.class);
        when(carol.hasPlayedBefore()).thenReturn(true);
        when(carol.getUniqueId()).thenReturn(CAROL_ID);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Carol")).thenReturn(null);
            bukkit.when(() -> Bukkit.getOfflinePlayer("Carol")).thenReturn(carol);
            assertEquals(CAROL_ID, PlayerTargets.uuid(sender, "Carol"));
        }
    }

    @Test void uuidRejectsUnknownAndNeverPlayedNames() {
        var ghost = mock(OfflinePlayer.class);
        when(ghost.hasPlayedBefore()).thenReturn(false);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Ghost")).thenReturn(null);
            bukkit.when(() -> Bukkit.getOfflinePlayer("Ghost")).thenReturn(ghost);
            var error = assertThrows(IllegalArgumentException.class, () -> PlayerTargets.uuid(sender, "Ghost"));
            assertTrue(error.getMessage().contains("見つかりません") && error.getMessage().contains("Ghost"), error.getMessage());

            bukkit.when(() -> Bukkit.getOfflinePlayer("Nobody")).thenReturn(null);
            assertThrows(IllegalArgumentException.class, () -> PlayerTargets.uuid(sender, "Nobody"));
        }
    }

    @Test void uuidWrapsConsoleSelectorFailure() {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.selectEntities(sender, "@p"))
                    .thenThrow(new IllegalArgumentException("no entity"));
            var error = assertThrows(IllegalArgumentException.class, () -> PlayerTargets.uuid(sender, "@p"));
            assertTrue(error.getMessage().contains("@p"), error.getMessage());
        }
    }
}
