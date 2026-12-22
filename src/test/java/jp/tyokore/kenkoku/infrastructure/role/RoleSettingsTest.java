package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Path;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RoleSettingsTest {
    @Test void defaultsToTheRolesDirectoryAndApplyingPermissions() {
        var config = new YamlConfiguration();
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/roles"), settings.directory());
        assertNull(settings.legacyFile());
        assertTrue(settings.applyPermissions());
    }

    @Test void readsConfiguredDirectoryAndDisabledApplication() {
        var config = new YamlConfiguration();
        config.set("roles.directory", "custom");
        config.set("roles.apply-permissions", false);
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/custom"), settings.directory());
        assertNull(settings.legacyFile());
        assertFalse(settings.applyPermissions());
    }

    @Test void usesTheParentOfTheLegacyRolesFileAsTheDirectory() {
        var config = new YamlConfiguration();
        config.set("roles.file", "roles/roles.conf");
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/roles"), settings.directory());
        assertEquals(Path.of("data/roles/roles.conf"), settings.legacyFile());
    }

    @Test void usesTheLegacyFileEvenWhenTheBundledDefaultDefinesTheDirectory() {
        var defaults = new YamlConfiguration();
        defaults.set("roles.directory", "roles");
        var config = new YamlConfiguration();
        config.setDefaults(defaults);
        config.set("roles.file", "legacy/roles.conf");
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/legacy"), settings.directory());
        assertEquals(Path.of("data/legacy/roles.conf"), settings.legacyFile());
    }

    @Test void prefersTheDirectoryOverTheLegacyFile() {
        var config = new YamlConfiguration();
        config.set("roles.file", "old/roles.conf");
        config.set("roles.directory", "custom");
        var settings = RoleSettings.from(config, Path.of("data"));
        assertEquals(Path.of("data/custom"), settings.directory());
        assertNull(settings.legacyFile());
    }

    @Test void rejectsBlankDirectory() {
        var config = new YamlConfiguration();
        config.set("roles.directory", " ");
        assertThrows(IllegalArgumentException.class, () -> RoleSettings.from(config, Path.of("data")));
    }
}
