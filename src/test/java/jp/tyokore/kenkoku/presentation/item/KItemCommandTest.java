package jp.tyokore.kenkoku.presentation.item;

import java.util.HashMap;
import java.util.List;
import jp.tyokore.kenkoku.infrastructure.country.CountryInvitationItem;
import jp.tyokore.kenkoku.infrastructure.country.CountryManagementItem;
import jp.tyokore.kenkoku.infrastructure.point.PointRegistrationItem;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.WalletFactory;
import jp.tyokore.kenkoku.infrastructure.trade.TradeTicket;
import jp.tyokore.kenkoku.presentation.npc.NpcSpawnEggListener;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class KItemCommandTest {
    private final OriginalItemGiveCommand give = mock(OriginalItemGiveCommand.class);
    private final BanknoteFactory notes = mock(BanknoteFactory.class);
    private final KItemCommand command = new KItemCommand(give, notes);
    private final CommandSender sender = mock(CommandSender.class);
    private final Player target = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);

    private void permittedTarget() {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(target.getName()).thenReturn("Alice");
        when(target.getInventory()).thenReturn(inventory);
        when(inventory.addItem(any())).thenReturn(new HashMap<>());
    }

    @Test void requiresPermission() {
        when(sender.hasPermission(anyString())).thenReturn(false);

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "wallet"});

        verifyNoInteractions(give, notes);
        verify(sender).sendMessage(contains("権限"));
    }

    @Test void givesAWallet() {
        permittedTarget();
        ItemStack wallet = mock(ItemStack.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<WalletFactory> wallets = mockStatic(WalletFactory.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
            wallets.when(WalletFactory::create).thenReturn(wallet);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "wallet"});

            verify(inventory).addItem(wallet);
            verify(sender).sendMessage(contains("wallet"));
        }
    }

    @Test void walletRejectsAValue() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "wallet", "5"});

        verify(sender).sendMessage(contains("値"));
    }

    @Test void givesAnInvitation() {
        permittedTarget();
        ItemStack invitation = mock(ItemStack.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<CountryInvitationItem> invitations = mockStatic(CountryInvitationItem.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
            invitations.when(CountryInvitationItem::create).thenReturn(invitation);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "country_invitation"});

            verify(inventory).addItem(invitation);
            verify(sender).sendMessage(contains("country_invitation"));
        }
    }

    @Test void invitationRejectsAValue() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "country_invitation", "5"});

        verify(sender).sendMessage(contains("値"));
    }

    @Test void givesACountryManagementBook() {
        permittedTarget();
        ItemStack book = mock(ItemStack.class);
        var meta = mock(org.bukkit.inventory.meta.ItemMeta.class);
        when(book.getItemMeta()).thenReturn(meta);
        when(meta.displayName()).thenReturn(net.kyori.adventure.text.Component.text("国管理の帳簿"));
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<CountryManagementItem> books = mockStatic(CountryManagementItem.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
            books.when(CountryManagementItem::create).thenReturn(book);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "country_management"});

            verify(inventory).addItem(book);
            verify(sender).sendMessage(contains("国管理の帳簿"));
        }
    }

    @Test void givesATradeTicket() {
        permittedTarget();
        ItemStack ticket = mock(ItemStack.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<TradeTicket> tickets = mockStatic(TradeTicket.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
            tickets.when(TradeTicket::create).thenReturn(ticket);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "trade_ticket"});

            verify(inventory).addItem(ticket);
            verify(sender).sendMessage(contains("trade_ticket"));
        }
    }

    @Test void countryManagementAndTradeTicketRejectAValue() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "country_management", "5"});
        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "trade_ticket", "5"});

        verify(inventory, never()).addItem(any());
        verify(sender, times(2)).sendMessage(contains("値"));
    }

    @Test void givesAPointRegistrationItem() {
        permittedTarget();
        ItemStack ticket = mock(ItemStack.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<PointRegistrationItem> items = mockStatic(PointRegistrationItem.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
            items.when(PointRegistrationItem::create).thenReturn(ticket);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "point_register"});

            verify(inventory).addItem(ticket);
            verify(sender).sendMessage(contains("point_register"));
        }
    }

    @Test void pointRegisterRejectsAValue() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "point_register", "5"});

        verify(inventory, never()).addItem(any());
        verify(sender).sendMessage(contains("値"));
    }

    @Test void givesABanknoteWithItsValue() {
        permittedTarget();
        ItemStack note = mock(ItemStack.class);
        when(notes.create(500)).thenReturn(note);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "banknote", "500"});

            verify(inventory).addItem(note);
        }
    }

    @Test void banknoteRejectsMissingOrNonPositiveValues() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "banknote"});
        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "banknote", "0"});
        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "banknote", "abc"});

        verify(notes, never()).create(anyLong());
        verify(sender).sendMessage(contains("正の整数"));
        verify(sender).sendMessage(contains("数値"));
    }

    @Test void givesASpawnEggForTheNpcId() {
        permittedTarget();
        ItemStack egg = mock(ItemStack.class);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
                MockedStatic<NpcSpawnEggListener> eggs = mockStatic(NpcSpawnEggListener.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(target);
            eggs.when(() -> NpcSpawnEggListener.egg(3)).thenReturn(egg);

            command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "spawn_egg", "3"});

            verify(inventory).addItem(egg);
        }
    }

    @Test void spawnEggRejectsMissingOrNonPositiveIds() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "spawn_egg"});
        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "spawn_egg", "0"});

        verify(sender).sendMessage(contains("正の整数"));
        verify(sender, times(2)).sendMessage(contains("NPC ID"));
    }

    @Test void spawnEggRejectsExtraArgumentsAsAnArgumentCountError() {
        permittedTarget();

        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice", "spawn_egg", "3", "extra"});

        verify(inventory, never()).addItem(any());
        verify(sender).sendMessage(contains("引数"));
    }

    @Test void delegatesAnyOtherIdentifierToTheOriginalItemCommand() {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kitem",
                new String[] {"give", "@s", "miner_potato", "2", "kenkoku:a", "1"});

        verify(give).onCommand(sender, null, "kitem",
                new String[] {"@s", "miner_potato", "2", "kenkoku:a", "1"});
    }

    @Test void rejectsUnknownSubcommandsAndMissingArguments() {
        when(sender.hasPermission(anyString())).thenReturn(true);

        command.onCommand(sender, null, "kitem", new String[] {"take", "Alice", "wallet"});
        command.onCommand(sender, null, "kitem", new String[] {"give", "Alice"});

        verify(give, never()).onCommand(any(), any(), anyString(), any());
        verify(sender, times(2)).sendMessage(contains("使い方"));
    }

    @Test void completesGivePlayerAndIdentifiers() {
        when(sender.hasPermission(anyString())).thenReturn(true);
        when(give.onTabComplete(any(), any(), anyString(), any(String[].class)))
                .thenReturn(List.of("miner_potato"));

        assertEquals(List.of("give"),
                command.onTabComplete(sender, null, "kitem", new String[] {""}));
        assertEquals(List.of("miner_potato", "wallet", "banknote", "spawn_egg", "country_invitation",
                        "country_management", "trade_ticket", "territory_claim", "guest_invitation",
                        "point_register"),
                command.onTabComplete(sender, null, "kitem", new String[] {"give", "Alice", ""}));
        assertEquals(List.of("miner_potato"),
                command.onTabComplete(sender, null, "kitem", new String[] {"give", "Alice", "miner_potato", ""}));

        when(sender.hasPermission(anyString())).thenReturn(false);
        assertTrue(command.onTabComplete(sender, null, "kitem", new String[] {""}).isEmpty());
    }
}
