package jp.tyokore.kenkoku.infrastructure.role;

import com.typesafe.config.ConfigList;
import com.typesafe.config.ConfigObject;
import com.typesafe.config.ConfigValue;
import com.typesafe.config.ConfigValueType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jp.tyokore.kenkoku.domain.role.RoleDefinition;
import jp.tyokore.kenkoku.infrastructure.npc.NpcDefinitionReader;

/**
 * Reads the single HOCON role file. A missing/unparseable file (or a missing
 * {@code roles} object) yields {@code fileOk=false}; each invalid role is
 * reported in {@code errors} while valid roles are still returned.
 * LuckPerms integration is out of scope.
 */
public final class RoleDefinitionReader {
    public record LoadResult(Map<String, RoleDefinition> definitions, List<String> errors, boolean fileOk) {
        public LoadResult {
            definitions = Map.copyOf(definitions);
            errors = List.copyOf(errors);
        }
    }

    public LoadResult load(Path file) {
        var errors = new ArrayList<String>();
        if (!Files.isRegularFile(file)) {
            errors.add("role file not found: " + file);
            return new LoadResult(Map.of(), errors, false);
        }
        ConfigObject root;
        try {
            root = NpcDefinitionReader.parse(file, NpcDefinitionReader.Format.HOCON);
        } catch (IOException | IllegalArgumentException e) {
            errors.add(file.getFileName() + ": " + e.getMessage());
            return new LoadResult(Map.of(), errors, false);
        }
        ConfigValue rolesValue = root.get("roles");
        if (!(rolesValue instanceof ConfigObject roles)) {
            errors.add(file.getFileName() + ": missing roles object");
            return new LoadResult(Map.of(), errors, false);
        }
        var definitions = new LinkedHashMap<String, RoleDefinition>();
        var ids = new ArrayList<>(roles.keySet());
        java.util.Collections.sort(ids);
        for (String id : ids) {
            try {
                definitions.put(id, decode(id, roles.get(id)));
            } catch (IllegalArgumentException e) {
                errors.add(id + ": " + e.getMessage());
            }
        }
        return new LoadResult(definitions, errors, true);
    }

    private static RoleDefinition decode(String id, ConfigValue value) {
        if (!(value instanceof ConfigObject role)) {
            throw new IllegalArgumentException("expected an object");
        }
        for (String field : role.keySet()) {
            if (!field.equals("name") && !field.equals("permissions")) {
                throw new IllegalArgumentException("unknown field: " + field);
            }
        }
        ConfigValue nameValue = role.get("name");
        if (nameValue == null || nameValue.valueType() != ConfigValueType.STRING) {
            throw new IllegalArgumentException("name is required text");
        }
        var permissions = new LinkedHashSet<String>();
        ConfigValue permissionsValue = role.get("permissions");
        if (permissionsValue != null) {
            if (!(permissionsValue instanceof ConfigList list)) {
                throw new IllegalArgumentException("permissions must be a list");
            }
            for (ConfigValue element : list) {
                if (element.valueType() != ConfigValueType.STRING) {
                    throw new IllegalArgumentException("permissions must be text");
                }
                permissions.add((String) element.unwrapped());
            }
        }
        // RoleDefinition validates the ID pattern, non-blank name and permissions.
        return new RoleDefinition(id, (String) nameValue.unwrapped(), permissions);
    }
}
