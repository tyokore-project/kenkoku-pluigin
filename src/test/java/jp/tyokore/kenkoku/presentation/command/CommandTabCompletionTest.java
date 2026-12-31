package jp.tyokore.kenkoku.presentation.command;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import jp.tyokore.kenkoku.application.country.CountryService;
import jp.tyokore.kenkoku.application.currency.BalanceService;
import jp.tyokore.kenkoku.application.npc.NpcRefreshService;
import jp.tyokore.kenkoku.application.npc.NpcReloadService;
import jp.tyokore.kenkoku.application.point.PointListService;
import jp.tyokore.kenkoku.application.point.TeleportService;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.domain.item.OriginalItemDefinitions;
import jp.tyokore.kenkoku.domain.point.TeleportPoint;
import jp.tyokore.kenkoku.infrastructure.country.CountryRepository;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BalanceRepository;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteRecovery;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import jp.tyokore.kenkoku.infrastructure.item.EmbeddedCommandEditor;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemFactory;
import jp.tyokore.kenkoku.infrastructure.item.OriginalItemRepository;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository;
import jp.tyokore.kenkoku.infrastructure.point.TeleportPointRepository.StoredPoint;
import jp.tyokore.kenkoku.infrastructure.trade.TradeRecovery;
import jp.tyokore.kenkoku.presentation.country.CountryAdminCommand;
import jp.tyokore.kenkoku.presentation.country.CountryUpdateCommand;
import jp.tyokore.kenkoku.presentation.country.NationalityAdminCommand;
import jp.tyokore.kenkoku.presentation.currency.BalanceAdminCommand;
import jp.tyokore.kenkoku.presentation.item.EmbeddedCommandCommand;
import jp.tyokore.kenkoku.presentation.item.KItemCommand;
import jp.tyokore.kenkoku.presentation.item.OriginalItemGiveCommand;
import jp.tyokore.kenkoku.presentation.npc.KUpdateCommand;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnCommand;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnEggListener;
import jp.tyokore.kenkoku.presentation.npc.NpcUpdateCommand;
import jp.tyokore.kenkoku.presentation.point.PointListCommand;
import jp.tyokore.kenkoku.presentation.point.PtpCommand;
import jp.tyokore.kenkoku.presentation.point.PtsCommand;
import jp.tyokore.kenkoku.presentation.recovery.RecoveryAdminCommand;
import jp.tyokore.kenkoku.presentation.role.RolePermissionApplier;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommandTabCompletionTest {
    private static final UUID ALICE_ID = UUID.fromString("3f9c1e2a-0000-4000-8000-000000000001");

    private static CommandSender permitted() {
        var sender = mock(CommandSender.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
        return sender;
    }

    private static CommandSender denied() {
        var sender = mock(CommandSender.class);
        when(sender.hasPermission(anyString())).thenReturn(false);
        return sender;
    }

    private static Player online(String name, UUID id) {
        var player = mock(Player.class);
        when(player.getName()).thenReturn(name);
        when(player.getUniqueId()).thenReturn(id);
        return player;
    }

    private static MockedStatic<Bukkit> onlinePlayers(Player... players) {
        var bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getOnlinePlayers).thenReturn(List.of(players));
        return bukkit;
    }

    @Test void balanceCompletesSubcommandAndPlayerUuidOnlyWithPermission() {
        var command = new BalanceAdminCommand(mock(BalanceRepository.class), mock(BalanceService.class),
                new CurrencySettings("共通", "円"), mock(Logger.class));
        try (var bukkit = onlinePlayers(online("Alice", ALICE_ID))) {
            assertEquals(List.of("get", "set", "add", "take"),
                    command.onTabComplete(permitted(), null, "kbalance", new String[] {""}));
            assertEquals(List.of("Alice", "@p", "@s"),
                    command.onTabComplete(permitted(), null, "kbalance", new String[] {"set", ""}));
            assertEquals(List.of("@p", "@s"),
                    command.onTabComplete(permitted(), null, "kbalance", new String[] {"set", "@"}));
            assertEquals(List.of("Alice"),
                    command.onTabComplete(permitted(), null, "kbalance", new String[] {"set", "Al"}));
            assertEquals(List.of(),
                    command.onTabComplete(permitted(), null, "kbalance", new String[] {"set", ALICE_ID.toString(), ""}));
            assertTrue(command.onTabComplete(denied(), null, "kbalance", new String[] {""}).isEmpty());
        }
    }

    @Test void countryCompletesSubcommandsCountryNamesKingAndPlayerUuid() throws Exception {
        var countries = mock(CountryRepository.class);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(1, "Alpha"), new CountryRepository.CountryName(2, "Beta")));
        var command = new CountryAdminCommand(countries, mock(CountryService.class), mock(CountryUpdateCommand.class),
                mock(RoleService.class), mock(RolePermissionApplier.class), player -> {});
        try (var bukkit = onlinePlayers(online("Alice", ALICE_ID))) {
            assertTrue(command.onTabComplete(permitted(), null, "kcountry", new String[0]).isEmpty());
            assertEquals(List.of("create", "rename", "delete", "king", "manage", "import", "export"),
                    command.onTabComplete(permitted(), null, "kcountry", new String[] {""}));
            assertEquals(List.of("add", "remove"),
                    command.onTabComplete(permitted(), null, "kcountry", new String[] {"king", ""}));
            assertEquals(List.of("Alpha", "Beta"),
                    command.onTabComplete(permitted(), null, "kcountry", new String[] {"rename", ""}));
            assertEquals(List.of("Alpha", "Beta"),
                    command.onTabComplete(permitted(), null, "kcountry", new String[] {"king", "add", ""}));
            assertEquals(List.of("Alice", "@p", "@s"),
                    command.onTabComplete(permitted(), null, "kcountry", new String[] {"king", "add", "Alpha", ""}));
            assertEquals(List.of("@s"),
                    command.onTabComplete(permitted(), null, "kcountry", new String[] {"king", "add", "Alpha", "@s"}));
            assertTrue(command.onTabComplete(denied(), null, "kcountry", new String[] {""}).isEmpty());
        }
    }

    @Test void hidesVanishedPlayersOnlyFromViewersWhoCannotSeeThem() {
        var viewer = mock(Player.class);
        var visible = online("Alice", ALICE_ID);
        var hidden = online("Hidden", UUID.randomUUID());
        when(viewer.canSee(visible)).thenReturn(true);
        try (var bukkit = onlinePlayers(visible, hidden)) {
            assertEquals(List.of("Alice", "@p", "@s"), CommandCompletions.onlinePlayers(viewer, ""));
            assertEquals(List.of("Alice", "Hidden"), CommandCompletions.onlinePlayers(permitted(), "").subList(0, 2));
        }
    }

    @Test void nationalityCompletesSubcommandPlayerAndCountryName() throws Exception {
        var countries = mock(CountryRepository.class);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(7, "New Town")));
        var command = new NationalityAdminCommand(mock(NationalityRepository.class), countries);
        try (var bukkit = onlinePlayers(online("Alice", ALICE_ID))) {
            assertEquals(List.of("set", "leave"),
                    command.onTabComplete(permitted(), null, "knationality", new String[] {""}));
            assertEquals(List.of("Alice", "@p", "@s"),
                    command.onTabComplete(permitted(), null, "knationality", new String[] {"set", ""}));
            assertEquals(List.of("New Town"),
                    command.onTabComplete(permitted(), null, "knationality", new String[] {"set", "Alice", ""}));
            assertEquals(List.of("Town"),
                    command.onTabComplete(permitted(), null, "knationality", new String[] {"set", "Alice", "new", "T"}));
            assertTrue(command.onTabComplete(permitted(), null, "knationality", new String[] {"leave", "Alice", ""}).isEmpty());
            assertTrue(command.onTabComplete(denied(), null, "knationality", new String[] {""}).isEmpty());
        }
    }

    @Test void npcSpawnCompletesModesAndNpcIds() throws Exception {
        var definitions = mock(NpcDefinitionRepository.class);
        when(definitions.npcIds()).thenReturn(List.of(3, 5));
        var command = new NpcSpawnCommand(mock(NpcSpawnEggListener.class), definitions);
        var sender = mock(Player.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
        assertEquals(List.of("egg", "place"),
                command.onTabComplete(sender, null, "npcspawn", new String[] {""}));
        assertTrue(command.onTabComplete(sender, null, "npcspawn", new String[]{"bad", ""}).isEmpty());
        assertEquals(List.of("3", "5"),
                command.onTabComplete(sender, null, "npcspawn", new String[] {"egg", ""}));
        var noPerm = mock(Player.class);
        when(noPerm.hasPermission(anyString())).thenReturn(false);
        assertTrue(command.onTabComplete(noPerm, null, "npcspawn", new String[] {""}).isEmpty());
        assertEquals(NpcSpawnEggListener.PERMISSION, "kenkoku.npc.spawn");
    }

    @Test void updateCommandsHaveNoArgumentCompletionButRespectPermissionShape() {
        var npcUpdate = new NpcUpdateCommand(mock(NpcRefreshService.class), Path.of("."), Path.of("."), "hocon");
        var kUpdate = new KUpdateCommand(mock(NpcRefreshService.class), mock(NpcReloadService.class),
                Path.of("."), Path.of("."), Path.of("."), "hocon", Path.of("."), () -> true);
        assertTrue(npcUpdate.onTabComplete(permitted(), null, "npcupdate", new String[] {""}).isEmpty());
        assertTrue(npcUpdate.onTabComplete(denied(), null, "npcupdate", new String[] {""}).isEmpty());
        assertTrue(kUpdate.onTabComplete(permitted(), null, "kupdate", new String[] {""}).isEmpty());
        assertTrue(kUpdate.onTabComplete(denied(), null, "kupdate", new String[] {""}).isEmpty());
    }

    @Test void recoveryCompletesPendingTargets() throws Exception {
        var trades = mock(TradeRecovery.class);
        when(trades.pendingIds(ALICE_ID)).thenReturn(List.of(7));
        var notes = mock(BanknoteRecovery.class);
        when(notes.pending(ALICE_ID)).thenReturn(java.util.Optional.of(
                new BanknoteRecovery.Pending(ALICE_ID, BanknoteRecovery.Kind.DEPOSIT, 100)));
        var command = new RecoveryAdminCommand(trades, notes, mock(Logger.class), "建国貨");
        assertEquals(List.of("list", "trade", "banknote"),
                command.onTabComplete(permitted(), null, "krecovery", new String[] {""}));
        var alice = online("Alice", ALICE_ID);
        try (var bukkit = onlinePlayers(alice)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(alice);
            bukkit.when(() -> Bukkit.getPlayerExact(ALICE_ID.toString())).thenReturn(alice);
            assertEquals(List.of("Alice", "@p", "@s"),
                    command.onTabComplete(permitted(), null, "krecovery", new String[] {"trade", ""}));
            var hidden = mock(Player.class);
            when(hidden.hasPermission(anyString())).thenReturn(true);
            assertTrue(command.onTabComplete(hidden, null, "krecovery", new String[] {"trade", "Alice", ""}).isEmpty());
            verify(trades, never()).pendingIds(ALICE_ID);
            assertEquals(List.of("7"),
                    command.onTabComplete(permitted(), null, "krecovery", new String[] {"trade", "Alice", ""}));
            assertEquals(List.of("7"),
                    command.onTabComplete(permitted(), null, "krecovery", new String[] {"trade", ALICE_ID.toString(), ""}));
            assertEquals(List.of("DEPOSIT"),
                    command.onTabComplete(permitted(), null, "krecovery",
                            new String[] {"banknote", ALICE_ID.toString(), ""}));
            assertEquals(List.of("100"),
                    command.onTabComplete(permitted(), null, "krecovery",
                            new String[] {"banknote", ALICE_ID.toString(), "DEPOSIT", ""}));
        }
        assertTrue(command.onTabComplete(denied(), null, "krecovery", new String[] {""}).isEmpty());
    }

    @Test void ptsCompletesRemoveAndPointNames() throws Exception {
        var points = mock(TeleportPointRepository.class);
        when(points.all()).thenReturn(List.of(new StoredPoint(1,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null))));
        var countries = mock(jp.tyokore.kenkoku.infrastructure.country.CountryRepository.class);
        when(countries.activeNames()).thenReturn(List.of(new CountryRepository.CountryName(5, "建国")));
        var command = new PtsCommand(points, countries, () -> { });
        var sender = mock(Player.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
        assertEquals(List.of("remove", "spawn"),
                command.onTabComplete(sender, null, "pts", new String[] {""}));
        assertEquals(List.of("spawn"),
                command.onTabComplete(sender, null, "pts", new String[] {"remove", ""}));
        assertEquals(List.of("建国", "-"),
                command.onTabComplete(sender, null, "pts", new String[] {"spawn", "10", ""}));
        var noPerm = mock(Player.class);
        when(noPerm.hasPermission(anyString())).thenReturn(false);
        assertTrue(command.onTabComplete(noPerm, null, "pts", new String[] {""}).isEmpty());
    }

    @Test void ptpCompletesPointNamesAndAdminTarget() throws Exception {
        var points = mock(TeleportPointRepository.class);
        when(points.all()).thenReturn(List.of(new StoredPoint(1,
                new TeleportPoint("spawn", "world", "minecraft:overworld", 0, 0, 0, 0, 0, null))));
        var command = new PtpCommand(points, mock(TeleportService.class));
        try (var bukkit = onlinePlayers(online("Alice", ALICE_ID))) {
            assertEquals(List.of("spawn"), command.onTabComplete(mock(CommandSender.class), null, "ptp", new String[] {""}));
            assertEquals(List.of("Alice", "@p", "@s"),
                    command.onTabComplete(permitted(), null, "ptp", new String[] {"spawn", ""}));
            assertTrue(command.onTabComplete(denied(), null, "ptp", new String[] {"spawn", ""}).isEmpty());
            // The fee comes last and is numeric, so there is nothing to complete.
            assertTrue(command.onTabComplete(permitted(), null, "ptp", new String[] {"spawn", "Alice", ""}).isEmpty());
        }
    }

    @Test void pointListHasNoArgumentCompletion() {
        var command = new PointListCommand(mock(PointListService.class));
        assertTrue(command.onTabComplete(mock(CommandSender.class), null, "ptlist", new String[] {""}).isEmpty());
    }

    @Test void kitemCompletesGivePlayerAndItemIdentifiers() throws Exception {
        var items = mock(OriginalItemRepository.class);
        when(items.all()).thenReturn(new OriginalItemDefinitions(List.of(
                new OriginalItemDefinitions.Definition(1, "apple_item", "minecraft:apple", "Apple",
                        List.of(), Map.of(), List.of()))));
        var definitions = mock(NpcDefinitionRepository.class);
        when(definitions.npcIds()).thenReturn(List.of(3, 52));
        var command = new KItemCommand(new OriginalItemGiveCommand(items, mock(OriginalItemFactory.class)),
                mock(jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory.class), definitions);
        assertEquals(List.of("52"), command.onTabComplete(permitted(), null, "kitem",
                new String[]{"give", "Alice", "spawn_egg", "5"}));
        try (var bukkit = onlinePlayers(online("Alice", ALICE_ID))) {
            assertEquals(List.of("give"),
                    command.onTabComplete(permitted(), null, "kitem", new String[] {""}));
            assertEquals(List.of("Alice", "@p", "@s"),
                    command.onTabComplete(permitted(), null, "kitem", new String[] {"give", ""}));
            assertEquals(List.of("apple_item", "wallet", "banknote", "spawn_egg", "country_invitation",
                            "country_management", "trade_ticket", "territory_claim", "guest_invitation",
                            "point_register"),
                    command.onTabComplete(permitted(), null, "kitem", new String[] {"give", "Alice", ""}));
            assertTrue(command.onTabComplete(denied(), null, "kitem", new String[] {""}).isEmpty());
        }
    }

    @Test void scriptArgumentsAndAllowedCommands() {
        var event = mock(org.bukkit.event.server.TabCompleteEvent.class);
        when(event.getSender()).thenReturn(mock(Player.class));
        when(event.getBuffer()).thenReturn("/kenkoku-country ap");
        new jp.tyokore.kenkoku.presentation.command.ScriptCompletions().complete(event);
        org.mockito.Mockito.verify(event).setCompletions(List.of("approvals"));
        var embed = new EmbeddedCommandCommand(mock(EmbeddedCommandEditor.class), List.of("say"));
        assertEquals(List.of("say"), embed.onTabComplete(permitted(), null, "kembed",
                new String[]{"use", "--keep", "s"}));
    }

    @Test void kembedCompletesTriggersAndConsumeFlags() {
        var command = new EmbeddedCommandCommand(mock(EmbeddedCommandEditor.class));
        var sender = mock(Player.class);
        when(sender.hasPermission(anyString())).thenReturn(true);
        assertEquals(List.of("use,drop"), command.onTabComplete(sender, null, "kembed", new String[]{"use,d"}));
        assertTrue(command.onTabComplete(sender, null, "kembed", new String[]{"use,u"}).isEmpty());
        var triggers = command.onTabComplete(sender, null, "kembed", new String[] {""});
        assertTrue(triggers.containsAll(List.of("acquire", "use", "drop", "clear")), triggers.toString());
        assertEquals(List.of("--consume", "--keep"),
                command.onTabComplete(sender, null, "kembed", new String[] {"use", "--"}));
        assertTrue(command.onTabComplete(sender, null, "kembed", new String[] {"use", "--consume", ""}).isEmpty());
        var noPerm = mock(Player.class);
        when(noPerm.hasPermission(anyString())).thenReturn(false);
        assertTrue(command.onTabComplete(noPerm, null, "kembed", new String[] {""}).isEmpty());
    }
}
