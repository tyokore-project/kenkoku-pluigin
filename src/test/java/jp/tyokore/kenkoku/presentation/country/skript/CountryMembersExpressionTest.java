package jp.tyokore.kenkoku.presentation.country.skript;

import java.util.List;
import java.util.UUID;
import jp.tyokore.kenkoku.application.role.RoleService;
import jp.tyokore.kenkoku.infrastructure.country.NationalityRepository;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CountryMembersExpressionTest {
    private final NationalityRepository nationalities = mock(NationalityRepository.class);
    private final RoleService roles = mock(RoleService.class);
    private final UUID onlineId = UUID.randomUUID();
    private final UUID offlineId = UUID.randomUUID();

    @Test void listsMembersWithNameOnlineStateAndRoles() throws Exception {
        OfflinePlayer online = mock(OfflinePlayer.class);
        OfflinePlayer offline = mock(OfflinePlayer.class);
        when(online.getName()).thenReturn("王様");
        when(online.isOnline()).thenReturn(true);
        when(offline.getName()).thenReturn("国民");
        when(offline.isOnline()).thenReturn(false);
        when(nationalities.members(7)).thenReturn(List.of(onlineId, offlineId));
        when(roles.rolesOf(onlineId)).thenReturn(List.of("king"));
        when(roles.rolesOf(offlineId)).thenReturn(List.of("2", "10", "builder"));
        when(roles.find("10")).thenReturn(java.util.Optional.of(
                new jp.tyokore.kenkoku.domain.role.RoleDefinition("10", "大臣", java.util.Set.of())));

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getOfflinePlayer(onlineId)).thenReturn(online);
            bukkit.when(() -> Bukkit.getOfflinePlayer(offlineId)).thenReturn(offline);

            assertArrayEquals(new String[] {
                    onlineId + "|王様|true|king",
                    offlineId + "|国民|false|大臣|2|builder"
            }, CountryMembersExpression.entries(nationalities, roles, 7));
        }
    }

    @Test void fallsBackToTheUuidWhenTheNameIsUnknown() throws Exception {
        OfflinePlayer unknown = mock(OfflinePlayer.class);
        when(nationalities.members(1)).thenReturn(List.of(offlineId));
        when(roles.rolesOf(offlineId)).thenReturn(List.of());

        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getOfflinePlayer(offlineId)).thenReturn(unknown);

            assertArrayEquals(new String[] {offlineId + "|" + offlineId + "|false|なし"},
                    CountryMembersExpression.entries(nationalities, roles, 1));
        }
    }
}
