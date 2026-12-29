package jp.tyokore.kenkoku.infrastructure.npc;

import com.typesafe.config.ConfigRenderOptions;
import com.typesafe.config.ConfigValueFactory;
import jp.tyokore.kenkoku.domain.npc.NpcFileDefinition;

/** Renders one NPC definition as JSON that {@link NpcDefinitionReader} reads back unchanged. */
public final class JsonNpcWriter {
    public String write(NpcFileDefinition npc) {
        return ConfigValueFactory.fromMap(HoconNpcWriter.root(npc))
                .render(ConfigRenderOptions.concise().setJson(true).setOriginComments(false));
    }
}
