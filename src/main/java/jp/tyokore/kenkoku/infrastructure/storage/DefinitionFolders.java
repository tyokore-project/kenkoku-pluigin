package jp.tyokore.kenkoku.infrastructure.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Creates the folders of the file-managed master data on startup and writes
 * their definitions. Existing files are never overwritten, so edits survive a
 * restart. Files starting with '_' are skipped by the readers.
 */
public final class DefinitionFolders {
    public record Template(String folder, String file) {}

    public static final List<Template> TEMPLATES = List.of(
            new Template("npcs", "_example.conf"),
            new Template("trades", "_example.conf"),
            new Template("items", "_example.conf"),
            new Template("countries", "_example.conf"),
            new Template("roles", "_example.conf"),
            new Template("roles/system", "king.conf"),
            new Template("items/system-items", "wallet.conf"),
            new Template("items/system-items", "banknote.conf"),
            new Template("items/system-items", "npc_spawn_egg.conf"),
            new Template("items/system-items", "country_invitation.conf"),
            new Template("items/system-items", "country_management.conf"),
            new Template("items/system-items", "trade_ticket.conf"),
            new Template("items/system-items", "territory_claim.conf"),
            new Template("items/system-items", "guest_invitation.conf"),
            new Template("items/system-items", "point_register.conf"));

    private DefinitionFolders() {}

    /** Creates the folders and writes each template when its file is missing. */
    public static List<Path> create(Path dataFolder) throws IOException {
        var folders = new ArrayList<Path>();
        for (Template template : TEMPLATES) {
            Path folder = Files.createDirectories(dataFolder.resolve(template.folder()));
            if (!folders.contains(folder)) folders.add(folder);
            Path file = folder.resolve(template.file());
            if (Files.exists(file)) continue;
            try (InputStream source = DefinitionFolders.class.getResourceAsStream(
                    "/templates/" + template.folder() + "/" + template.file())) {
                if (source == null) throw new IOException("Missing template " + template.folder() + "/" + template.file());
                Files.copy(source, file);
            }
        }
        return folders;
    }
}
