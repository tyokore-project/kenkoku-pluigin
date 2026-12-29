package jp.tyokore.kenkoku.presentation.currency;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository.Target;
import jp.tyokore.kenkoku.infrastructure.storage.JdbcStore;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Coin;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Quote;
import jp.tyokore.kenkoku.infrastructure.treasury.Exchange.Reserve;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExchangeCommandTest {
    private static final String APPROVE = "kenkoku.exchange.approve";

    private final Exchange exchange = mock(Exchange.class);
    private final CasteRepository memberships = mock(CasteRepository.class);
    private final Logger logger = mock(Logger.class);
    private final ExchangeCommand command = new ExchangeCommand(exchange, memberships, logger, "G", java.nio.file.Path.of("."));
    private final Player player = mock(Player.class);
    private final UUID actor = UUID.randomUUID();

    private final UUID townOrg = UUID.randomUUID();
    private final UUID otherOrg = UUID.randomUUID();
    private final Target countryManager = new Target("1", "北国", true);
    private final Target townManager = new Target(townOrg.toString(), "New Town", true);
    private final Target townMember = new Target(townOrg.toString(), "New Town", false);

    private Coin gCoin() {
        return new Coin("G", null, "G", "G", 1, 1, 0, 0, 1000);
    }

    private Coin managedCoin() {
        return new Coin("coin-managed", "1", "My Coin", "ドル", 100, 1, 0, 0, 42);
    }

    private Coin proposedCoin() {
        return new Coin("coin-proposed", otherOrg.toString(), "Prop Coin", "ユーロ", 2, 1, 10, 3, 7);
    }

    @BeforeEach void setUp() throws Exception {
        when(player.getUniqueId()).thenReturn(actor);
        when(memberships.targets(actor)).thenReturn(List.of(countryManager, townManager));
    }

    private boolean run(String... args) {
        return command.onCommand(player, null, "kfx", args);
    }

    @Test void rejectsConsoleUnknownSubcommandsAndMissingArguments() {
        var sender = mock(CommandSender.class);
        assertTrue(command.onCommand(sender, null, "kfx", new String[]{"list"}));
        verify(sender).sendMessage("§c[エラー] §fゲーム内で実行してください。");
        assertFalse(run());
        assertFalse(run("unknown"));
        assertFalse(run("list", "1", "extra"));
        assertFalse(run("create", "ドル"));
        assertFalse(run("deposit", "100"));
        assertFalse(run("quote", "100", "G"));
        verifyNoInteractions(exchange);
    }

    @Test void listsCurrenciesWithOwnBalanceAndRatesWithoutIdentifiers() throws Exception {
        var unset = new Coin("coin-unset", otherOrg.toString(), "Unset Coin", "ポンド", 0, 0, 0, 0, 3);
        when(exchange.list(actor)).thenReturn(List.of(gCoin(), managedCoin(), proposedCoin(), unset));
        assertTrue(run("list"));
        verify(player).sendMessage(contains("G 残高 1000 G、1 G = 1 G"));
        verify(player).sendMessage(contains("My Coin 残高 42 ドル、100 G = 1 ドル"));
        verify(player).sendMessage(contains("Prop Coin 残高 7 ユーロ、2 G = 1 ユーロ、提案レート 10 G = 3 ユーロ"));
        verify(player).sendMessage(contains("Unset Coin 残高 3 ポンド、レート未設定"));
        verify(player, never()).sendMessage(contains("coin-managed"));
        verify(player, never()).sendMessage(contains(otherOrg.toString()));
        verify(player, never()).sendMessage(contains("coin-proposed"));
    }

    @Test void listPagingUsesSharedPageAndRejectsOutOfRange() throws Exception {
        var coins = new java.util.ArrayList<Coin>();
        for (int i = 1; i <= 11; i++) {
            coins.add(new Coin("coin-" + i, "1", "Coin" + i, "ドル", 1, 1, 0, 0, i));
        }
        when(exchange.list(actor)).thenReturn(coins);
        assertTrue(run("list", "2"));
        verify(player).sendMessage(contains("Coin11 残高 11"));
        verify(player, never()).sendMessage(contains("Coin10"));
        assertTrue(run("list", "3"));
        verify(player).sendMessage("§c[エラー] §fページは1〜2で指定してください。");
        when(exchange.list(actor)).thenReturn(List.of());
        assertTrue(run("list"));
        verify(player).sendMessage(contains("- なし"));
    }

    @Test void createsCurrencyWithSpacedNamesForManagedOrganization() throws Exception {
        assertTrue(run("create", "ドル", "New", "Coin", "New", "Town"));
        verify(exchange).create(actor, townOrg.toString(), "New Coin", "ドル");
        verify(player).sendMessage(contains("通貨「New Coin」を作成しました"));
    }

    @Test void createRejectsNonManagerAndAmbiguousOrganization() throws Exception {
        when(memberships.targets(actor)).thenReturn(List.of(townMember));
        assertTrue(run("create", "ドル", "New", "Coin", "New", "Town"));
        verify(player).sendMessage("§c[エラー] §f権限がありません。");
        verify(exchange, never()).create(any(), any(), any(), any());

        var town = new Target(UUID.randomUUID().toString(), "Town", true);
        when(memberships.targets(actor)).thenReturn(List.of(townManager, town));
        assertTrue(run("create", "ドル", "X", "New", "Town"));
        verify(player).sendMessage(contains("一意に特定できません"));
        verify(exchange, never()).create(any(), any(), any(), any());
    }

    @Test void editsManagedCurrencyWithSpacedOldAndNewNames() throws Exception {
        var coin = managedCoin();
        when(exchange.list(actor)).thenReturn(List.of(gCoin(), coin));
        assertTrue(run("edit", "新単位", "New", "Name", "My", "Coin"));
        verify(exchange).edit(actor, coin, "New Name", "新単位");
        verify(player).sendMessage(contains("通貨「New Name」に変更しました"));
    }

    @Test void editRejectsKnownNonManagerOrganization() throws Exception {
        var coin = new Coin("coin-foreign", townOrg.toString(), "My Coin", "ドル", 100, 1, 0, 0, 42);
        when(memberships.targets(actor)).thenReturn(List.of(townMember));
        when(exchange.list(actor)).thenReturn(List.of(coin));
        assertTrue(run("edit", "新単位", "New Name", "My Coin"));
        verify(player).sendMessage("§c[エラー] §f権限がありません。");
        verify(exchange, never()).edit(any(), any(), any(), any());
    }

    @Test void deleteRequiresExplicitConfirmationAndCurrentAuthority() throws Exception {
        var coin = managedCoin();
        when(exchange.list(actor)).thenReturn(List.of(coin));
        assertTrue(run("delete", "My", "Coin"));
        verify(exchange, never()).delete(any(), any());
        verify(player).sendMessage(contains("/kfx confirm-delete My Coin"));
        var other = new Coin("two", "1", "My Coin confirm", "G", 1, 1, 0, 0, 0);
        when(exchange.list(actor)).thenReturn(List.of(coin, other));
        assertTrue(run("delete", "My", "Coin", "confirm"));
        verify(exchange, never()).delete(any(), any());
        assertTrue(run("delete", "My", "Coin"));
        verify(exchange, never()).delete(any(), any());
        when(memberships.targets(actor)).thenReturn(List.of());
        assertTrue(command.onTabComplete(player, null, "kfx", new String[]{"confirm-delete", ""}).isEmpty());
        assertTrue(run("confirm-delete", "My", "Coin"));
        verify(exchange, never()).delete(any(), any());
        when(memberships.targets(actor)).thenReturn(List.of(countryManager));
        assertTrue(run("delete", "My", "Coin"));
        assertTrue(run("confirm-delete", "My", "Coin"));
        verify(exchange, times(1)).delete(actor, coin);
        verify(player).sendMessage(contains("通貨「My Coin」を削除しました"));
    }

    @Test void deleteWithConfirmTokenAfterPromptDeletesAndWithoutPromptFails() throws Exception {
        var coin = managedCoin();
        when(exchange.list(actor)).thenReturn(List.of(coin));
        assertTrue(run("confirm-delete", "My", "Coin"));
        verify(player).sendMessage(contains("先に /kfx delete"));
        verify(exchange, never()).delete(any(), any());
        assertTrue(run("delete", "My", "Coin"));
        assertTrue(run("confirm-delete", "My", "Coin"));
        verify(exchange, times(1)).delete(actor, coin);
    }

    @Test void proposesPositiveRatesAndRejectsInvalidAmounts() throws Exception {
        var coin = managedCoin();
        when(exchange.list(actor)).thenReturn(List.of(coin));
        assertTrue(run("propose", "10", "3", "My", "Coin"));
        verify(exchange).propose(actor, coin, 10, 3);
        verify(player).sendMessage(contains("レート提案を登録しました"));
        for (String amount : List.of("0", "-1", "abc", "9223372036854775808")) {
            assertTrue(run("propose", amount, "3", "My Coin"));
            assertTrue(run("propose", "10", amount, "My Coin"));
        }
        verify(exchange, times(1)).propose(any(), any(), anyLong(), anyLong());
        verify(player, atLeastOnce()).sendMessage(contains("金額は1〜"));
    }

    @Test void approveRequiresPermissionAndMatchingProposal() throws Exception {
        var coin = proposedCoin();
        when(exchange.list(actor)).thenReturn(List.of(coin));
        assertTrue(run("approve", "10", "3", "Prop Coin"));
        verify(player).sendMessage("§c[エラー] §f権限がありません。");
        verify(exchange, never()).approve(any(), any());

        when(player.hasPermission(APPROVE)).thenReturn(true);
        assertTrue(run("approve", "9", "3", "Prop Coin"));
        verify(player).sendMessage(contains("提案されたレートと一致しません"));
        verify(exchange, never()).approve(any(), any());

        assertTrue(run("approve", "10", "3", "Prop", "Coin"));
        verify(exchange).approve(actor, coin);
        verify(player).sendMessage(contains("レート提案を承認しました"));
    }

    @Test void reserveRequiresMembershipAndShowsDepositedAndLocked() throws Exception {
        when(exchange.reserve(actor, townOrg.toString())).thenReturn(new Reserve(500, 200));
        assertTrue(run("reserve", "New", "Town"));
        verify(exchange).reserve(actor, townOrg.toString());
        verify(player).sendMessage(contains("入金済み 500 G、ロック中 200 G"));

        assertTrue(run("reserve", "Unknown", "Town"));
        verify(player).sendMessage(contains("組織が見つかりません"));
        verify(exchange, times(1)).reserve(any(), any());
    }

    @Test void depositAndWithdrawTransferReserveWithManagerRuleForWithdraw() throws Exception {
        when(exchange.transfer(actor, townOrg.toString(), 100, true)).thenReturn(new Reserve(600, 200));
        when(exchange.transfer(actor, townOrg.toString(), 50, false)).thenReturn(new Reserve(450, 200));
        assertTrue(run("deposit", "100", "New", "Town"));
        verify(exchange).transfer(actor, townOrg.toString(), 100, true);
        verify(player).sendMessage(contains("入金済みは 600 G"));
        assertTrue(run("withdraw", "50", "New", "Town"));
        verify(exchange).transfer(actor, townOrg.toString(), 50, false);
        verify(player).sendMessage(contains("入金済みは 450 G"));

        when(memberships.targets(actor)).thenReturn(List.of(townMember));
        assertTrue(run("withdraw", "10", "New Town"));
        verify(player).sendMessage("§c[エラー] §f権限がありません。");
        verify(exchange, times(1)).transfer(actor, townOrg.toString(), 50, false);
        assertTrue(run("deposit", "0", "New Town"));
        verify(player).sendMessage(contains("金額は1〜"));
    }

    @Test void quoteOnlyPresentsAndExchangeExecutesSameQuote() throws Exception {
        var from = gCoin();
        var to = managedCoin();
        var quote = new Quote(from, to, 100, 100, 50);
        when(exchange.list(actor)).thenReturn(List.of(from, to));
        when(exchange.quote(from, to, 100)).thenReturn(quote);

        assertTrue(run("quote", "100", "G", "My", "Coin"));
        verify(exchange, never()).exchange(any(), any());
        verify(player).sendMessage(contains("100 G（G） → 50 My Coin（ドル）（100 G相当）"));
        verify(player).sendMessage(contains("/kfx exchange 100 G My Coin"));

        assertTrue(run("exchange", "100", "G", "My", "Coin"));
        verify(exchange, times(1)).exchange(actor, quote);
        verify(player).sendMessage(contains("交換しました：100 G（G） → 50 My Coin（ドル）"));
    }

    @Test void exchangeFirstRunPresentsQuoteAndChangedQuoteIsNotExecuted() throws Exception {
        var from = gCoin();
        var to = managedCoin();
        var first = new Quote(from, to, 100, 100, 50);
        var changed = new Quote(from, to, 100, 100, 40);
        when(exchange.list(actor)).thenReturn(List.of(from, to));
        when(exchange.quote(from, to, 100)).thenReturn(first, changed, changed);

        assertTrue(run("exchange", "100", "G", "My Coin"));
        verify(exchange, never()).exchange(any(), any());
        verify(player).sendMessage(contains("100 G（G） → 50 My Coin（ドル）"));

        assertTrue(run("exchange", "100", "G", "My Coin"));
        verify(player).sendMessage(contains("見積が変わりました"));
        verify(exchange, never()).exchange(any(), any());

        assertTrue(run("exchange", "100", "G", "My Coin"));
        verify(exchange, times(1)).exchange(actor, changed);
    }

    @Test void exchangeWithExplicitConfirmWithoutQuoteFails() throws Exception {
        var from = gCoin();
        var to = managedCoin();
        when(exchange.list(actor)).thenReturn(List.of(from, to));
        when(exchange.quote(from, to, 100)).thenReturn(new Quote(from, to, 100, 100, 50));
        assertTrue(run("exchange", "100", "G", "My Coin", "confirm"));
        verify(player).sendMessage(contains("先に /kfx quote"));
        verify(exchange, never()).exchange(any(), any());
    }

    @Test void uncertainOutcomeIsReportedOnceAndSqlFailuresAreLogged() throws Exception {
        when(exchange.transfer(actor, townOrg.toString(), 5, true))
                .thenThrow(JdbcStore.UncertainTransactionException.class);
        assertTrue(run("deposit", "5", "New Town"));
        verify(exchange, times(1)).transfer(actor, townOrg.toString(), 5, true);
        verify(player).sendMessage(contains("再実行せず運営に確認"));

        when(exchange.reserve(actor, townOrg.toString())).thenThrow(new SQLException("boom"));
        assertTrue(run("reserve", "New Town"));
        verify(player).sendMessage(contains("処理に失敗しました"));
        verify(logger).log(eq(Level.SEVERE), contains("Exchange operation failed"), any(Throwable.class));

        when(exchange.list(actor)).thenThrow(new IllegalArgumentException("この組織で操作する権限がありません。"));
        assertTrue(run("list"));
        verify(player).sendMessage("§c[エラー] §fこの組織で操作する権限がありません。");
    }

    @Test void completesSubcommandsByMembershipManagerAndApprovePermission() throws Exception {
        assertEquals(
                List.of("list", "create", "edit", "delete", "propose", "reserve", "deposit", "withdraw", "quote", "exchange"),
                command.onTabComplete(player, null, "kfx", new String[]{""}));
        when(player.hasPermission(APPROVE)).thenReturn(true);
        assertTrue(command.onTabComplete(player, null, "kfx", new String[]{""}).contains("approve"));

        when(memberships.targets(actor)).thenReturn(List.of(townMember));
        when(player.hasPermission(APPROVE)).thenReturn(false);
        assertEquals(List.of("list", "reserve", "deposit", "quote", "exchange"),
                command.onTabComplete(player, null, "kfx", new String[]{""}));

        when(memberships.targets(actor)).thenReturn(List.of());
        when(player.hasPermission(APPROVE)).thenReturn(false);
        assertEquals(List.of("list", "quote", "exchange"),
                command.onTabComplete(player, null, "kfx", new String[]{""}));
        assertTrue(command.onTabComplete(mock(CommandSender.class), null, "kfx", new String[]{""}).isEmpty());
    }

    @Test void completesOrganizationsAmountsStayFreeAndWithdrawIsManagerOnly() throws Exception {
        when(memberships.targets(actor)).thenReturn(List.of(countryManager, townMember));
        assertEquals(List.of("Town"),
                command.onTabComplete(player, null, "kfx", new String[]{"reserve", "New", "T"}));
        assertEquals(List.of("Town"),
                command.onTabComplete(player, null, "kfx", new String[]{"deposit", "50", "New", ""}));
        assertEquals(List.of("北国"),
                command.onTabComplete(player, null, "kfx", new String[]{"withdraw", "50", ""}));
        assertTrue(command.onTabComplete(player, null, "kfx", new String[]{"deposit", ""}).isEmpty());
        assertTrue(command.onTabComplete(player, null, "kfx", new String[]{"propose", ""}).isEmpty());
        assertTrue(command.onTabComplete(player, null, "kfx", new String[]{"quote", ""}).isEmpty());
        assertTrue(command.onTabComplete(player, null, "kfx", new String[]{"list", ""}).isEmpty());
    }

    @Test void completesSpacedCurrencyNamesFilteredByManagementAndProposal() throws Exception {
        var managed = managedCoin();
        var foreign = proposedCoin();
        when(exchange.approvable(actor)).thenReturn(List.of(foreign));
        when(exchange.list(actor)).thenReturn(List.of(gCoin(), managed, foreign));

        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"create", "ドル", "New", "Coin", "New", "T"}).contains("Town"));
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"delete", "My", ""}).contains("Coin"));
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"delete", "Other"}).isEmpty());
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"propose", "10", "1", "My", ""}).contains("Coin"));
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"edit", "単位", "NewName", "My", ""}).contains("Coin"));
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"quote", "100", "G", "My", ""}).contains("Coin"));

        when(player.hasPermission(APPROVE)).thenReturn(true);
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"approve", "10", "3", "Prop", ""}).contains("Coin"));
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"approve", "9", "3", "Prop", ""}).isEmpty());

        when(player.hasPermission(APPROVE)).thenReturn(false);
        assertTrue(command.onTabComplete(player, null, "kfx",
                new String[]{"approve", "10", "3", "Prop", ""}).isEmpty());
    }

    @Test void exportOnlyApprovedRates(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var exporter = new ExchangeCommand(exchange, memberships, logger, "G", dir);
        var output = dir.resolve("exchange-rates.yml");
        exporter.onCommand(player, null, "kfx", new String[]{"export"});
        assertFalse(java.nio.file.Files.exists(output));
        when(player.hasPermission(APPROVE)).thenReturn(true);
        when(exchange.list(actor)).thenReturn(List.of(gCoin(), proposedCoin()));
        exporter.onCommand(player, null, "kfx", new String[]{"export"});
        String yaml = java.nio.file.Files.readString(output);
        assertTrue(yaml.contains("Prop Coin") && yaml.contains("gold: 2"));
        assertFalse(yaml.contains("gold: 10") || yaml.contains("balance"));
    }
}
