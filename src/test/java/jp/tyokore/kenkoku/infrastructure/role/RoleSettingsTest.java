package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoleSettingsTest {
    @Test void defaultsToRolesFileAndApplyingPermissions() {
        var config = new YamlConfiguration();
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/roles/roles.conf"), settings.file());
        assertTrue(settings.applyPermissions());
    }

    @Test void readsConfiguredFileAndDisabledApplication() {
        var config = new YamlConfiguration();
        config.set("roles.file", "custom.conf");
        config.set("roles.apply-permissions", false);
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/custom.conf"), settings.file());
        assertFalse(settings.applyPermissions());
    }

    @Test void rejectsBlankFile() {
        var config = new YamlConfiguration();
        config.set("roles.file", " ");
        assertThrows(IllegalArgumentException.class, () -> RoleSettings.from(config, Path.of("data")));
    }
}
