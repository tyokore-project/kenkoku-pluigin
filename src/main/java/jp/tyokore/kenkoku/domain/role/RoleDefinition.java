package jp.tyokore.kenkoku.domain.role;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** One role definition from master data. The ID is the HOCON key. */
public record RoleDefinition(String id, String name, Set<String> permissions) {
    public static final Pattern ID_PATTERN = Pattern.compile("[a-z0-9_-]{1,255}");

    public RoleDefinition {
        if (id == null || !ID_PATTERN.matcher(id).matches()) {
            throw new IllegalArgumentException("Role ID must match [a-z0-9_-]{1,255}: " + id);
        }
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Role name is required");
        Objects.requireNonNull(permissions, "permissions");
        var copy = new LinkedHashSet<String>();
        for (String permission : permissions) {
            if (permission == null || permission.isBlank()) {
                throw new IllegalArgumentException("Role permissions must be non-blank");
            }
            copy.add(permission);
        }
        permissions = Collections.unmodifiableSet(copy);
    }
}
