package jp.tyokore.kenkoku.presentation.command;

import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.infrastructure.organization.CasteRepository.Target;
import org.bukkit.command.CommandSender;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScopeNamesTest {
    @Test void duplicateAndNumericNamesDoNotOverrideIdentifiers() {
        var a = new Target("12", "Town", true);
        var b = new Target(UUID.randomUUID().toString(), "town", false);
        var c = new Target(UUID.randomUUID().toString(), "12", true);
        var names = ScopeNames.labels(List.of(a, b, c));
        assertThrows(IllegalArgumentException.class, () -> ScopeNames.resolve(names, "Town"));
        assertEquals("12", ScopeNames.resolve(names, "12").id());
        assertEquals(c.id(), ScopeNames.resolve(names, "組織:12").id());
        for (var target : names) assertEquals(target, ScopeNames.resolve(names, target.name()));
    }

    @Test void pageBoundaryAndEmptyList() {
        var sender = mock(CommandSender.class);
        var rows = java.util.stream.IntStream.rangeClosed(1, 11).mapToObj(Integer::toString).toList();
        CommandList.page(sender, "組織", rows, "2", "/korg list");
        verify(sender).sendMessage("§7- §f11");
        verify(sender, never()).sendMessage("§7- §f10");
        assertThrows(IllegalArgumentException.class, () -> CommandList.page(sender, "組織", rows, "3", "/korg list"));
        CommandList.page(sender, "組織", List.of(), "1", "/korg list");
        verify(sender).sendMessage("§7- なし");
    }
}
