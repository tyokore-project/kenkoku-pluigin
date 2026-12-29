package jp.tyokore.kenkoku.presentation.currency;

import jp.tyokore.kenkoku.application.currency.BalanceService;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BalanceAdminCommandTest {
    @TempDir Path directory;

    @Test void rejectsUnauthorizedAndInvalidRequestsWithoutChangingBalance() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repo = new BalanceRepository(store);
            var command = new BalanceAdminCommand(repo, new BalanceService(repo), new CurrencySettings("共通", "円"), mock(Logger.class));
            var sender = mock(CommandSender.class);
            String id = UUID.randomUUID().toString();
            command.onCommand(sender, null, "kbalance", new String[]{"set", id, "100"});
            assertEquals(0, repo.get(UUID.fromString(id)));
            verify(sender).sendMessage("§c[エラー] §f権限がありません。");
            when(sender.hasPermission("kenkoku.balance.admin")).thenReturn(true);
            try (var bukkit = mockStatic(Bukkit.class)) {
                for (String[] args : new String[][]{{}, {"set", id}, {"add", id, "-1"}, {"set", id, "9223372036854775808"}, {"get", "bad"}, {"reset", id, "0"}, {"get", id, "0"}}) {
                    assertTrue(command.onCommand(sender, null, "kbalance", args));
                }
            }
            assertEquals(0, repo.get(UUID.fromString(id)));
        }
    }

    @Test void appliesCorrectionsDisplaysConfiguredUnitAndReportsSaveFailure() throws Exception {
        try (var store = JdbcStore.open(directory); var bukkit = mockStatic(Bukkit.class)) {
            var repo = new BalanceRepository(store);
            var command = new BalanceAdminCommand(repo, new BalanceService(repo), new CurrencySettings("共通", "円"), mock(Logger.class));
            var sender = mock(CommandSender.class);
            when(sender.hasPermission("kenkoku.balance.admin")).thenReturn(true);
            String id = UUID.randomUUID().toString();
            command.onCommand(sender, null, "kbalance", new String[]{"set", id, "100"});
            command.onCommand(sender, null, "kbalance", new String[]{"add", id, "20"});
            command.onCommand(sender, null, "kbalance", new String[]{"take", id, "30"});
            command.onCommand(sender, null, "kbalance", new String[]{"take", id, "100"});
            assertEquals(90, repo.get(UUID.fromString(id)));
            command.onCommand(sender, null, "kbalance", new String[]{"get", id});
            verify(sender).sendMessage("§a=== 残高 ===");
            verify(sender).sendMessage("§7名前不明: §a90 円");
            store.close();
            command.onCommand(sender, null, "kbalance", new String[]{"set", id, "1"});
            verify(sender).sendMessage("§c[エラー] §f残高の保存・取得に失敗しました。");
        }
    }

    @Test void acceptsNameAndSingleSelectorButRejectsMultiple() throws Exception {
        try (var store = JdbcStore.open(directory)) {
            var repo = new BalanceRepository(store);
            var command = new BalanceAdminCommand(repo, new BalanceService(repo), new CurrencySettings("共通", "円"), mock(Logger.class));
            var sender = mock(CommandSender.class);
            when(sender.hasPermission("kenkoku.balance.admin")).thenReturn(true);
            UUID id = UUID.randomUUID();
            Player alice = mock(Player.class);
            when(alice.getUniqueId()).thenReturn(id);
            when(alice.getName()).thenReturn("Alice");
            Player bob = mock(Player.class);
            when(bob.getUniqueId()).thenReturn(UUID.randomUUID());
            try (var bukkit = mockStatic(Bukkit.class)) {
                bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
                bukkit.when(() -> Bukkit.selectEntities(sender, "@p")).thenReturn(List.of(alice));
                bukkit.when(() -> Bukkit.selectEntities(sender, "@a")).thenReturn(List.of(alice, bob));

                command.onCommand(sender, null, "kbalance", new String[] {"set", "Alice", "100"});
                assertEquals(100, repo.get(id));
                command.onCommand(sender, null, "kbalance", new String[] {"add", "@p", "20"});
                assertEquals(120, repo.get(id));
                command.onCommand(sender, null, "kbalance", new String[] {"set", "@a", "999"});
                assertEquals(120, repo.get(id));
                verify(sender).sendMessage(contains("1人だけ"));
            }
        }
    }
}
