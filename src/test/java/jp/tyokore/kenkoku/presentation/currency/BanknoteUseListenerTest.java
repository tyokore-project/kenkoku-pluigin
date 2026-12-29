package jp.tyokore.kenkoku.presentation.currency;

import java.util.UUID;
import jp.tyokore.kenkoku.application.currency.BanknoteService;
import jp.tyokore.kenkoku.application.currency.BanknoteService.DepositResult;
import jp.tyokore.kenkoku.infrastructure.currency.BanknoteFactory;
import jp.tyokore.kenkoku.infrastructure.currency.CurrencySettings;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BanknoteUseListenerTest {
    private final BanknoteService service = mock(BanknoteService.class);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final CurrencySettings currency = new CurrencySettings("共通通貨", "G");

    @Test void notifiesImmediatelyWhenTheOutcomeIsUncertain() {
        var event = event(DepositResult.SAVE_FAILED);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        String message = sentMessage();
        assertTrue(message.contains("結果が不明"), message);
        assertTrue(message.contains("運営に連絡"), message);
        verify(event.event()).setCancelled(true);
        verify(service, never()).confirm(any());
        verify(player, never()).swingMainHand();
        verify(player, never()).swingOffHand();
    }

    @Test void persistsTheReducedStackBeforeConfirmation() {
        var fixture = event(DepositResult.DEPOSITED);
        var original = fixture.event().getItem();
        var smaller = mock(ItemStack.class);
        when(original.clone()).thenReturn(smaller);
        var inventory = player.getInventory();
        var hand = fixture.event().getHand();
        when(inventory.getItem(hand)).thenReturn(original, smaller);
        when(service.use(eq(id), eq(original), eq(1), any())).thenAnswer(call -> {
            call.<java.util.function.IntConsumer>getArgument(3).accept(2);
            return new BanknoteService.Use(DepositResult.DEPOSITED, 100, 100);
        });
        new BanknoteUseListener(service, () -> 1, currency).onInteract(fixture.event());
        var order = inOrder(smaller, inventory, player, service);
        order.verify(smaller).setAmount(2);
        order.verify(inventory).setItem(hand, smaller);
        order.verify(player).saveData();
        order.verify(service).confirm(id);
    }

    @Test void swingsTheMainHandAfterADeposit() {
        var event = event(DepositResult.DEPOSITED, org.bukkit.inventory.EquipmentSlot.HAND);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        verify(player).swingMainHand();
        verify(player, never()).swingOffHand();
    }

    @Test void swingsTheOffHandAfterADeposit() {
        var event = event(DepositResult.DEPOSITED, org.bukkit.inventory.EquipmentSlot.OFF_HAND);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        verify(player).swingOffHand();
        verify(player, never()).swingMainHand();
    }

    @Test void showsTheBalanceAfterADeposit() {
        var event = event(DepositResult.DEPOSITED, 500);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        assertEquals("所持金: 500 G", sentActionBar());
    }

    @Test void fallsBackToTheDepositedValueWhenTheBalanceIsUnknown() {
        var event = event(DepositResult.DEPOSITED, -1);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        assertEquals("入金: 100 G", sentActionBar());
    }

    @Test void pendingRecoveryMentionsThePreviousBanknoteOperation() {
        var event = event(DepositResult.PENDING_RECOVERY);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        assertEquals("[エラー] 前回の紙幣処理が未確定のため入金できません。運営に連絡してください。", sentMessage());
    }

    @Test void acceptsTheBanknoteIdentifierOnAnotherMaterial() {
        var event = event(DepositResult.DEPOSITED, org.bukkit.inventory.EquipmentSlot.HAND, 500,
                org.bukkit.Material.MAP, BanknoteFactory.IDENTIFIER);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        var item = event.event().getItem();
        verify(service).use(eq(id), eq(item), eq(1), any());
        assertEquals("所持金: 500 G", sentActionBar());
    }

    @Test void ignoresItemsWithoutTheBanknoteIdentifierEvenWithTheConfiguredMaterial() {
        var event = event(DepositResult.DEPOSITED, org.bukkit.inventory.EquipmentSlot.HAND, 500,
                jp.tyokore.kenkoku.infrastructure.item.SystemItems.banknote().material(), null);

        new BanknoteUseListener(service, () -> 1, currency).onInteract(event.event());

        verify(service, never()).use(any(), any(), anyInt(), any());
        verify(event.event(), never()).setCancelled(anyBoolean());
    }

    private record Fixture(PlayerInteractEvent event) {}

    private Fixture event(DepositResult result) {
        return event(result, org.bukkit.inventory.EquipmentSlot.HAND, -1);
    }

    private Fixture event(DepositResult result, long balance) {
        return event(result, org.bukkit.inventory.EquipmentSlot.HAND, balance);
    }

    private Fixture event(DepositResult result, org.bukkit.inventory.EquipmentSlot hand) {
        return event(result, hand, -1);
    }

    private Fixture event(DepositResult result, org.bukkit.inventory.EquipmentSlot hand, long balance) {
        return event(result, hand, balance, org.bukkit.Material.PAPER, BanknoteFactory.IDENTIFIER);
    }

    private Fixture event(DepositResult result, org.bukkit.inventory.EquipmentSlot hand, long balance,
            org.bukkit.Material material, String identifier) {
        ItemStack item = mock(ItemStack.class);
        when(item.getType()).thenReturn(material);
        if (identifier != null) {
            org.bukkit.inventory.meta.ItemMeta meta = mock(org.bukkit.inventory.meta.ItemMeta.class);
            org.bukkit.persistence.PersistentDataContainer data =
                    mock(org.bukkit.persistence.PersistentDataContainer.class);
            when(item.hasItemMeta()).thenReturn(true);
            when(item.getItemMeta()).thenReturn(meta);
            when(meta.getPersistentDataContainer()).thenReturn(data);
            when(data.get(jp.tyokore.kenkoku.infrastructure.item.ItemIdentity.KEY,
                    org.bukkit.persistence.PersistentDataType.STRING)).thenReturn(identifier);
        }
        when(player.getUniqueId()).thenReturn(id);
        var inventory = mock(org.bukkit.inventory.PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItem(hand)).thenReturn(item);
        when(service.use(eq(id), eq(item), eq(1), any())).thenReturn(new BanknoteService.Use(result, 100, balance));
        var event = mock(PlayerInteractEvent.class);
        when(event.getAction()).thenReturn(Action.RIGHT_CLICK_AIR);
        when(event.getItem()).thenReturn(item);
        when(event.getPlayer()).thenReturn(player);
        when(event.getHand()).thenReturn(hand);
        return new Fixture(event);
    }

    private String sentActionBar() {
        var captor = ArgumentCaptor.forClass(Component.class);
        verify(player).sendActionBar(captor.capture());
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(captor.getValue());
    }

    private String sentMessage() {
        var captor = ArgumentCaptor.forClass(Component.class);
        verify(player).sendMessage(captor.capture());
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
                .plainText().serialize(captor.getValue());
    }
}
