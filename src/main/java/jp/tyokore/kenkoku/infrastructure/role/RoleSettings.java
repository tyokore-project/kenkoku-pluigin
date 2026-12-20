package jp.tyokore.kenkoku.infrastructure.role;

import java.nio.file.Path;
import java.util.Objects;
import org.bukkit.configuration.ConfigurationSection;

/** Role settings: definition directory (master data) and whether permissions are applied. */
public record RoleSettings(Path directory, boolean applyPermissions) {
    public RoleSettings {
        Objects.requireNonNull(directory, "directory");
        if (directory.toString().isBlank()) throw new IllegalArgumentException("roles.directory must be non-blank");
    }

    public static RoleSettings from(ConfigurationSection config, Path dataFolder) {
        Objects.requireNonNull(config);
        Objects.requireNonNull(dataFolder);
        String directory = config.getString("roles.directory", "roles");
        if (directory == null || directory.isBlank()) {
            throw new IllegalArgumentException("roles.directory must be non-blank");
        }
        return new RoleSettings(dataFolder.resolve(directory), config.getBoolean("roles.apply-permissions", true));
    }
}
