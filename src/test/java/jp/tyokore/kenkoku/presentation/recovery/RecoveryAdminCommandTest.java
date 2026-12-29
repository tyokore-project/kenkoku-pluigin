package jp.tyokore.kenkoku.presentation.recovery;

import java.nio.file.Path;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RecoveryAdminCommandTest {
    @TempDir Path directory;

    private final UUID player = UUID.randomUUID();
    private final Logger logger = mock(Logger.class);
    private final CommandSender sender = mock(CommandSender.class);

    @Test void listsPendingTradesAndBanknotesAndReportsEmpty() throws Exception {
        try (var store = JdbcStore.open(directory); var bukkit = mockStatic(Bukkit.class)) {
            var trades = new TradeRecovery(store);
            var notes = new BanknoteRecovery(store);
            var command = new RecoveryAdminCommand(trades, notes, logger, "建国貨");
            when(sender.hasPermission(RecoveryAdminCommand.PERMISSION)).thenReturn(true);

            command.onCommand(sender, null, "krecovery", new String[] {"list"});
            verify(sender).sendMessage("§e## 取引・紙幣の復旧待ち (1/1)");
            verify(sender).sendMessage("§7- なし");

            var online = mock(Player.class);
            when(online.getName()).thenReturn("Alice");
            bukkit.when(() -> Bukkit.getPlayer(player)).thenReturn(online);
            trades.markPending(player, 7, "PROCESSING");
            assertTrue(notes.begin(player, BanknoteRecovery.Kind.DEPOSIT, 100));
            command.onCommand(sender, null, "krecovery", new String[] {"list"});

            verify(sender).sendMessage(contains("取引 ID"));
            verify(sender).sendMessage(contains("紙幣 種別"));
            verify(sender).sendMessage(contains("通貨: §e建国貨"));
            verify(sender, atLeastOnce()).sendMessage(contains("Alice"));
            verify(sender, atLeastOnce()).sendMessage(contains("ID: §e7"));
            verify(sender, atLeastOnce()).sendMessage(contains("PROCESSING"));
            verify(sender, atLeastOnce()).sendMessage(contains("DEPOSIT"));
            verify(sender, atLeastOnce()).sendMessage(contains("100"));
        }
    }

    @Test void resolvesOnlyTheExactlyIdentifiedTrade() throws Exception {
        try (var store = JdbcStore.open(directory); var bukkit = mockStatic(Bukkit.class)) {
            var trades = new TradeRecovery(store);
            var command = new RecoveryAdminCommand(trades, new BanknoteRecovery(store), logger, "建国貨");
            when(sender.hasPermission(RecoveryAdminCommand.PERMISSION)).thenReturn(true);
            when(sender.getName()).thenReturn("Admin");
            trades.markPending(player, 7, "PROCESSING");

            // Wrong trade ID, then a nonexistent target: neither resolves nor errors.
            command.onCommand(sender, null, "krecovery", new String[] {"trade", player.toString(), "8"});
            assertTrue(trades.isPending(player, 7));
            command.onCommand(sender, null, "krecovery",
                    new String[] {"trade", UUID.randomUUID().toString(), "7"});
            assertTrue(trades.isPending(player, 7));
            verify(sender, atLeast(2)).sendMessage(contains("保留はありません"));

            command.onCommand(sender, null, "krecovery", new String[] {"trade", player.toString(), "7", "--reason"});
            assertTrue(trades.isPending(player, 7));
            command.onCommand(sender, null, "krecovery",
                    new String[] {"trade", player.toString(), "7", "--reason", "確認済み", "返金なし"});
            assertFalse(trades.isPending(player, 7));
            verify(logger).info(argThat((String message) -> message.contains("Admin")
                    && message.contains(player.toString()) && message.contains("trade")
                    && message.contains("7") && message.contains("reason=確認済み 返金なし")));
            verify(sender).sendMessage(contains("解除しました"));
        }
    }

    @Test void resolvesOnlyTheExactlyIdentifiedBanknote() throws Exception {
        try (var store = JdbcStore.open(directory); var bukkit = mockStatic(Bukkit.class)) {
            var notes = new BanknoteRecovery(store);
            var command = new RecoveryAdminCommand(new TradeRecovery(store), notes, logger, "建国貨");
            when(sender.hasPermission(RecoveryAdminCommand.PERMISSION)).thenReturn(true);
            when(sender.getName()).thenReturn("Admin");
            assertTrue(notes.begin(player, BanknoteRecovery.Kind.WITHDRAWAL, 40));

            command.onCommand(sender, null, "krecovery",
                    new String[] {"banknote", player.toString(), "DEPOSIT", "40"});
            assertTrue(notes.pending(player).isPresent());
            command.onCommand(sender, null, "krecovery",
                    new String[] {"banknote", player.toString(), "WITHDRAWAL", "41"});
            assertTrue(notes.pending(player).isPresent());

            command.onCommand(sender, null, "krecovery",
                    new String[] {"banknote", player.toString(), "WITHDRAWAL", "40"});
            assertTrue(notes.pending(player).isEmpty());
            verify(logger).info(argThat((String message) -> message.contains("Admin")
                    && message.contains(player.toString()) && message.contains("banknote") && message.contains("currency=G")
                    && message.contains("WITHDRAWAL") && message.contains("40") && message.contains("reason=未指定")));
        }
    }

    @Test void rejectsWithoutPermissionAndRejectsInvalidArguments() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var trades = new TradeRecovery(store);
            var notes = new BanknoteRecovery(store);
            var command = new RecoveryAdminCommand(trades, notes, logger, "建国貨");
            trades.markPending(player, 7, "PROCESSING");

            when(sender.hasPermission(RecoveryAdminCommand.PERMISSION)).thenReturn(false);
            command.onCommand(sender, null, "krecovery", new String[] {"trade", player.toString(), "7"});
            assertTrue(trades.isPending(player, 7));
            verify(sender).sendMessage(contains("権限"));

            when(sender.hasPermission(RecoveryAdminCommand.PERMISSION)).thenReturn(true);
            try (var bukkit = mockStatic(Bukkit.class)) {
                for (String[] args : new String[][]{{}, {"unknown"}, {"list", "extra"},
                        {"trade", player.toString()}, {"trade", player.toString(), "abc"},
                        {"trade", "bad-uuid", "7"}, {"banknote", player.toString(), "DEPOSIT"},
                        {"banknote", player.toString(), "OTHER", "1"},
                        {"banknote", player.toString(), "DEPOSIT", "abc"}}) {
                    assertTrue(command.onCommand(sender, null, "krecovery", args));
                }
            }
            assertTrue(trades.isPending(player, 7));
            verify(sender, atLeast(8)).sendMessage(contains("/krecovery"));
            verify(sender).sendMessage(contains("見つかりません"));
        }
    }

    @Test void acceptsNameAndSingleSelectorButRejectsMultiple() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var trades = new TradeRecovery(store);
            var command = new RecoveryAdminCommand(trades, new BanknoteRecovery(store), logger, "建国貨");
            when(sender.hasPermission(RecoveryAdminCommand.PERMISSION)).thenReturn(true);
            when(sender.getName()).thenReturn("Admin");
            Player alice = mock(Player.class);
            when(alice.getUniqueId()).thenReturn(player);
            Player bob = mock(Player.class);
            trades.markPending(player, 7, "PROCESSING");
            try (var bukkit = mockStatic(Bukkit.class)) {
                bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
                bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(alice, bob));

                command.onCommand(sender, null, "krecovery", new String[] {"trade", "@a", "7"});
                assertTrue(trades.isPending(player, 7));
                verify(sender).sendMessage(contains("1人だけ"));

                command.onCommand(sender, null, "krecovery", new String[] {"trade", "Alice", "7"});
                assertFalse(trades.isPending(player, 7));
            }
            trades.markPending(player, 8, "PROCESSING");
            try (var bukkit = mockStatic(Bukkit.class)) {
                bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
                command.onCommand(sender, null, "krecovery", new String[] {"trade", "@p", "8"});
                assertFalse(trades.isPending(player, 8));
            }
        }
    }
}
