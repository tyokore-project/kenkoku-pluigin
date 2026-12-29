package jp.tyokore.kenkoku.presentation.role;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.role.RoleRepository;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoleAdminCommandTest {
    private final RoleService service = mock(RoleService.class);
    private final RolePermissionApplier applier = mock(RolePermissionApplier.class);
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final CountryRepository countries = mock(CountryRepository.class);
    private final CommandSender sender = mock(CommandSender.class);
    private final UUID aliceId = UUID.randomUUID();
    private final Player alice = mock(Player.class);
    @SuppressWarnings("unchecked")
    private final Supplier<Boolean> reload = mock(Supplier.class);
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach void mockBukkit() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
        bukkit.when(() -> Bukkit.getPlayer(aliceId)).thenReturn(alice);
        bukkit.when(() -> Bukkit.selectEntities(any(), eq("@p"))).thenReturn(List.of(alice));
    }

    @AfterEach void closeBukkit() {
        bukkit.close();
    }

    private RoleAdminCommand command() throws Exception {
        when(alice.getUniqueId()).thenReturn(aliceId);
        when(alice.getName()).thenReturn("Alice");
        when(applier.apply(alice)).thenReturn(true);
        when(reload.get()).thenReturn(true);
        when(service.definitions()).thenReturn(new java.util.TreeMap<>(Map.of(
                "king", new RoleDefinition("king", "国王", Set.of("kenkoku.role.king")),
                "commoner", new RoleDefinition("commoner", "平民", Set.of()))));
        when(service.find("king")).thenReturn(java.util.Optional.of(new RoleDefinition("king", "国王", Set.of())));
        when(countries.activeNames()).thenReturn(List.of(
                new CountryRepository.CountryName(1, "建国"),
                new CountryRepository.CountryName(2, "秋津")));
        Supplier<Collection<Player>> online = () -> List.of(alice);
        return new RoleAdminCommand(service, applier, online, reload, nationalities, countries);
    }

    @Test void invalidRoleNeverReachesRepository() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        command().onCommand(sender, null, "krole", new String[]{"remove", "Alice", "BAD!"});
        verify(sender).sendMessage(contains("§c[エラー] §f役職IDは"));
        verify(service, never()).remove(aliceId, "BAD!");
    }

    @Test void assignsRemovesAndReapplies() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"assign", "Alice", "king"});
        verify(service).assign(aliceId, "king");
        verify(applier).apply(alice);
        command.onCommand(sender, null, "krole", new String[] {"remove", "Alice", "king"});
        verify(service).remove(aliceId, "king");
        verify(applier, times(2)).apply(alice);
        verify(sender, times(2)).sendMessage(contains("国王"));
    }

    @Test void listsStoredHoldersWithCountryAndReloads() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(service.allAssignments()).thenReturn(List.of(new RoleRepository.Assignment(aliceId, "king")));
        when(nationalities.memberships()).thenReturn(java.util.Map.of(aliceId, 1));
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list"});
        verify(sender).sendMessage(contains("国王"));
        verify(sender).sendMessage(contains("Alice (建国)"));
        verify(service, times(1)).allAssignments();
        command.onCommand(sender, null, "krole", new String[] {"reload"});
        verify(reload).get();
        verify(sender).sendMessage(contains("再読込しました"));
    }

    @Test void listUsesTheUnifiedDisplayFormat() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(service.allAssignments()).thenReturn(List.of(new RoleRepository.Assignment(aliceId, "king")));
        when(nationalities.memberships()).thenReturn(java.util.Map.of(aliceId, 1));
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list"});
        var messages = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(sender, times(5)).sendMessage(messages.capture());
        assertEquals(List.of(
                "§a=== 役職一覧 ===",
                "§e## 平民", "§7- なし",
                "§e## 国王", "§7- §fAlice (建国)"), messages.getAllValues());
    }

    @Test void listsOfflineHoldersAndResolvesEachNameOnce() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID carolId = UUID.randomUUID();
        OfflinePlayer carol = mock(OfflinePlayer.class);
        when(carol.getName()).thenReturn("Carol");
        bukkit.when(() -> Bukkit.getPlayer(carolId)).thenReturn(null);
        bukkit.when(() -> Bukkit.getOfflinePlayer(carolId)).thenReturn(carol);
        when(service.allAssignments()).thenReturn(List.of(
                new RoleRepository.Assignment(carolId, "king"),
                new RoleRepository.Assignment(carolId, "commoner")));
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list"});
        verify(sender, times(2)).sendMessage(contains("Carol (無所属)"));
        bukkit.verify(() -> Bukkit.getOfflinePlayer(carolId), times(1));
        verify(carol, times(1)).getName();
        verify(nationalities, times(1)).memberships();
    }

    @Test void listsAssignmentsForRolesWithoutDefinition() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(service.allAssignments()).thenReturn(List.of(new RoleRepository.Assignment(aliceId, "former_king")));
        when(nationalities.memberships()).thenReturn(java.util.Map.of(aliceId, 2));
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list"});
        verify(sender).sendMessage(contains("former_king (定義なし)"));
        verify(sender).sendMessage(contains("Alice (秋津)"));
    }

    @Test void listsStoredAssignmentsEvenWithoutDefinitions() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(service.allAssignments()).thenReturn(List.of(new RoleRepository.Assignment(aliceId, "king")));
        when(nationalities.memberships()).thenReturn(java.util.Map.of(aliceId, 1));
        var command = command();
        when(service.definitions()).thenReturn(Map.of());
        command.onCommand(sender, null, "krole", new String[] {"list"});
        verify(sender).sendMessage(contains("king (定義なし)"));
        verify(sender).sendMessage(contains("Alice (建国)"));
        verify(sender, never()).sendMessage(contains("役職が登録されていません"));
    }

    @Test void reportsNoRolesOnlyWhenDefinitionsAndAssignmentsAreEmpty() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(service.allAssignments()).thenReturn(List.of());
        var command = command();
        when(service.definitions()).thenReturn(Map.of());
        command.onCommand(sender, null, "krole", new String[] {"list"});
        verify(sender).sendMessage(contains("登録されていません"));
    }

    @Test void filtersListByExactCountryName() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        UUID carolId = UUID.randomUUID();
        OfflinePlayer carol = mock(OfflinePlayer.class);
        when(carol.getName()).thenReturn("Carol");
        bukkit.when(() -> Bukkit.getOfflinePlayer(carolId)).thenReturn(carol);
        when(service.allAssignments()).thenReturn(List.of(
                new RoleRepository.Assignment(aliceId, "king"),
                new RoleRepository.Assignment(carolId, "king")));
        when(nationalities.memberships()).thenReturn(java.util.Map.of(aliceId, 1, carolId, 2));
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list", "建国"});
        verify(sender).sendMessage(contains("Alice (建国)"));
        verify(sender, never()).sendMessage(contains("Carol"));
        verify(sender, never()).sendMessage(contains("秋津"));
    }

    @Test void unknownCountryNameIsReported() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list", "アトランティス"});
        verify(sender).sendMessage(contains("存在しない国名"));
    }

    @Test void applyFailureIsReportedAsFailureNotSuccess() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(applier.apply(alice)).thenReturn(false);
        var command = command();
        when(applier.apply(alice)).thenReturn(false);
        command.onCommand(sender, null, "krole", new String[] {"assign", "Alice", "king"});
        verify(sender).sendMessage(contains("反映に失敗"));
        verify(sender, never()).sendMessage(contains("付与しました"));
    }

    @Test void reloadFailureIsReportedAsFailure() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var command = command();
        when(reload.get()).thenReturn(false);
        command.onCommand(sender, null, "krole", new String[] {"reload"});
        verify(sender).sendMessage(contains("再読込に失敗"));
        verify(sender, never()).sendMessage(contains("再読込しました"));
    }

    @Test void listReadFailureReportsReadFailureNotSaveFailure() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        doThrow(new java.sql.SQLException("down")).when(service).allAssignments();
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"list"});
        verify(sender).sendMessage(argThat((String m) -> m.contains("読込に失敗")));
        verify(sender, never()).sendMessage(contains("保存に失敗"));
    }

    @Test void rejectsWithoutPermissionUnknownPlayerAndBadArguments() throws Exception {
        var command = command();
        when(sender.hasPermission(anyString())).thenReturn(false);
        command.onCommand(sender, null, "krole", new String[] {"assign", "Alice", "king"});
        verifyNoInteractions(service);
        verify(sender).sendMessage(contains("権限"));

        when(sender.hasPermission(anyString())).thenReturn(true);
        command.onCommand(sender, null, "krole", new String[] {"assign", "Bob", "king"});
        verify(sender).sendMessage(contains("Bob"));
        command.onCommand(sender, null, "krole", new String[] {"assign", "Alice"});
        command.onCommand(sender, null, "krole", new String[] {"bogus"});
        command.onCommand(sender, null, "krole", new String[] {});
        verify(service, never()).assign(any(), any());
    }

    @Test void unknownRoleFromServiceIsReported() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        doThrow(new IllegalArgumentException("未知の役職です: ghost")).when(service).assign(aliceId, "ghost");
        var command = command();
        command.onCommand(sender, null, "krole", new String[] {"assign", "Alice", "ghost"});
        verify(applier, never()).apply(any());
        verify(sender).sendMessage(contains("ghost"));
    }

    @Test void completesSubcommandsPlayersAndRolesOnlyWithPermission() throws Exception {
        var command = command();
        when(sender.hasPermission(anyString())).thenReturn(true);
        assertEquals(List.of("list", "assign", "remove", "reload"),
                command.onTabComplete(sender, null, "krole", new String[] {""}));
        assertEquals(List.of("Alice", "@p", "@s"),
                command.onTabComplete(sender, null, "krole", new String[] {"assign", ""}));
        assertEquals(List.of("king"),
                command.onTabComplete(sender, null, "krole", new String[] {"assign", "Alice", "k"}));
        assertEquals(List.of("commoner", "king"),
                command.onTabComplete(sender, null, "krole", new String[] {"remove", "Alice", ""}));
        assertEquals(List.of("建国", "秋津", "--page"),
                command.onTabComplete(sender, null, "krole", new String[] {"list", ""}));
        assertEquals(List.of("建国"),
                command.onTabComplete(sender, null, "krole", new String[] {"list", "建"}));
        when(sender.hasPermission(anyString())).thenReturn(false);
        assertTrue(command.onTabComplete(sender, null, "krole", new String[] {""}).isEmpty());
    }

    @Test void acceptsSelectorUuidAndOfflineKnownPlayer() throws Exception {
        when(sender.hasPermission(anyString())).thenReturn(true);
        var command = command();

        command.onCommand(sender, null, "krole", new String[] {"assign", "@p", "king"});
        command.onCommand(sender, null, "krole", new String[] {"assign", aliceId.toString(), "king"});
        verify(service, times(2)).assign(aliceId, "king");

        UUID carolId = UUID.randomUUID();
        OfflinePlayer carol = mock(OfflinePlayer.class);
        when(carol.hasPlayedBefore()).thenReturn(true);
        when(carol.getUniqueId()).thenReturn(carolId);
        when(carol.getName()).thenReturn("Carol");
        bukkit.when(() -> Bukkit.getOfflinePlayer("Carol")).thenReturn(carol);
        bukkit.when(() -> Bukkit.getPlayer(carolId)).thenReturn(null);
        bukkit.when(() -> Bukkit.getOfflinePlayer(carolId)).thenReturn(carol);
        command.onCommand(sender, null, "krole", new String[] {"assign", "Carol", "king"});
        verify(service).assign(carolId, "king");
        verify(applier, times(2)).apply(alice);
        verify(applier, never()).apply(argThat(p -> !p.equals(alice)));

        bukkit.when(() -> Bukkit.selectEntities(any(), eq("@a")))
                .thenReturn(List.of(alice, mock(Player.class)));
        command.onCommand(sender, null, "krole", new String[] {"assign", "@a", "king"});
        verify(sender).sendMessage(contains("1人だけ"));
    }
}
