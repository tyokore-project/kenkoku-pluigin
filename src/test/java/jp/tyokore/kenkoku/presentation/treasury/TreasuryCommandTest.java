package jp.tyokore.kenkoku.presentation.treasury;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.bukkit.entity.Player;
import org.bukkit.command.CommandSender;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Entry;
import jp.tyokore.kenkoku.infrastructure.treasury.Treasury.Action;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;

class TreasuryCommandTest {
    private final Treasury treasury = mock(Treasury.class);
    private final CasteRepository memberships = mock(CasteRepository.class);
    private final TreasuryCommand command = new TreasuryCommand(treasury, memberships, mock(Logger.class));
    private final Player player = mock(Player.class);
    private final UUID actor = UUID.randomUUID();

    @BeforeEach void setUp() {
        when(player.getUniqueId()).thenReturn(actor);
    }

    private boolean run(String... args) {
        return command.onCommand(player, null, "treasury", args);
    }

    @Test void rejectsConsoleInvalidArgumentsAndInvalidAmountsBeforeTransfer() {
        assertTrue(command.onCommand(mock(CommandSender.class), null, "treasury", new String[]{"balance", "1"}));
        assertFalse(run("balance"));
        assertTrue(run("history", "1", "extra"));
        assertFalse(run("withdraw", "1"));
        assertFalse(run("invalid", "1"));
        for (String amount : List.of("0", "-1", "1.5", "+1", "9223372036854775808")) {
            assertTrue(run("deposit", "1", amount));
            assertTrue(run("withdraw", "1", amount));
        }
        verifyNoInteractions(treasury);
    }

    @Test void showsBalanceAndSuccessfulTransfersInG() throws Exception {
        when(treasury.balance(actor, "1")).thenReturn(100L);
        when(treasury.transfer(actor, "1", 100, Action.DEPOSIT)).thenReturn(200L);
        when(treasury.transfer(actor, "1", 50, Action.WITHDRAW)).thenReturn(150L);
        assertTrue(run("balance", "1"));
        assertTrue(run("deposit", "1", "100"));
        assertTrue(run("withdraw", "1", "50"));
        verify(player).sendMessage(contains("100 G です"));
        verify(player).sendMessage(contains("国庫残高は 200 G"));
        verify(player).sendMessage(contains("国庫残高は 150 G"));
    }

    @Test void historyShowsOperatorDirectionAmountAndJapanTime() throws Exception {
        String id = UUID.randomUUID().toString();
        when(treasury.history(actor, id)).thenReturn(List.of(new Entry(id, "G", actor, 0, 5, Action.WITHDRAW)));
        try (var bukkit = mockStatic(org.bukkit.Bukkit.class)) {
            bukkit.when(() -> org.bukkit.Bukkit.getPlayer(actor)).thenReturn(player);
            when(player.getName()).thenReturn("Alice");
            assertTrue(run("history", id));
            verify(player).sendMessage(contains("1970/01/01 09:00:00 出金 5 G Alice"));
        }
        assertTrue(run("history", "1"));
        verify(player).sendMessage(contains("履歴はありません"));
    }

    @Test void reportsDenialAndNeverRetriesAnUncertainTransfer() throws Exception {
        when(treasury.balance(actor, "1")).thenThrow(new IllegalArgumentException("権限がありません。"));
        assertTrue(run("balance", "1"));
        verify(player).sendMessage("§c[エラー] §f権限がありません。");
        when(treasury.transfer(actor, "1", 5, Action.DEPOSIT)).thenThrow(JdbcStore.UncertainTransactionException.class);
        assertTrue(run("deposit", "1", "5"));
        verify(treasury, times(1)).transfer(actor, "1", 5, Action.DEPOSIT);
        verify(player).sendMessage(contains("再実行せず"));
    }

    @Test void investigatorMustDisambiguateEvenWhenOneTargetIsLocal() throws Exception {
        when(player.hasPermission("kenkoku.treasury.investigate")).thenReturn(true);
        var country = new CasteRepository.Target("7", "青空", true);
        var group = new CasteRepository.Target(UUID.randomUUID().toString(), "青空", false);
        when(memberships.targets(actor)).thenReturn(List.of(country));
        when(memberships.namedForInvestigation("青空")).thenReturn(List.of(country, group));
        run("history", "青空");
        verify(treasury, never()).investigate(any(), any());
        run("history", "国:青空");
        verify(treasury).investigate(actor, "7");
        run("history", "組織:青空#" + group.id().substring(0, 8));
        verify(treasury).investigate(actor, group.id());
    }

    @Test void investigationRequiresDedicatedPermissionAndNeverFallsBackOnAuditFailure() throws Exception {
        when(player.isOp()).thenReturn(true);
        assertTrue(run("history", "1"));
        verify(treasury).history(actor, "1");
        verify(treasury, never()).investigate(any(), any());
        when(player.hasPermission("kenkoku.treasury.investigate")).thenReturn(true);
        when(treasury.investigate(actor, "2")).thenThrow(new java.sql.SQLException("audit unavailable"));
        assertTrue(run("history", "2"));
        verify(treasury).investigate(actor, "2");
        verify(treasury, never()).history(actor, "2");
        verify(player).sendMessage(contains("処理に失敗"));
        assertTrue(run("balance", "2"));
        verify(treasury).balance(actor, "2");
    }

    @Test void completesActionsAndOnlyThePlayersMemberships() throws Exception {
        when(memberships.targets(actor)).thenReturn(List.of(
                new CasteRepository.Target("1", "北国", true), new CasteRepository.Target("22", "New Town", false)));
        assertEquals(List.of("deposit"), command.onTabComplete(player, null, "treasury", new String[]{"dep"}));
        assertEquals(List.of("Town"), command.onTabComplete(player, null, "treasury", new String[]{"history", "New", "T"}));
        assertEquals(List.of("北国"), command.onTabComplete(player, null, "treasury", new String[]{"withdraw", ""}));
        assertTrue(run("deposit", "New", "Town", "50"));
        verify(treasury).transfer(actor, "22", 50, Action.DEPOSIT);
        assertTrue(command.onTabComplete(mock(CommandSender.class), null, "treasury", new String[]{""}).isEmpty());
    }
}
