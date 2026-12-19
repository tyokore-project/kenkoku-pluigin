package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Path;
import java.util.Objects;
import org.bukkit.configuration.ConfigurationSection;

/** Role settings: definition file (master data) and whether permissions are applied. */
public record RoleSettings(Path file, boolean applyPermissions) {
    public RoleSettings {
        Objects.requireNonNull(file, "file");
        if (file.toString().isBlank()) throw new IllegalArgumentException("roles.file must be non-blank");
    }

    public static RoleSettings from(ConfigurationSection config, Path dataFolder) {
        Objects.requireNonNull(config);
        Objects.requireNonNull(dataFolder);
        String file = config.getString("roles.file", "roles/roles.conf");
        if (file == null || file.isBlank()) throw new IllegalArgumentException("roles.file must be non-blank");
        return new RoleSettings(dataFolder.resolve(file), config.getBoolean("roles.apply-permissions", true));
    }
}
