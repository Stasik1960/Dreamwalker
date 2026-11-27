package dev.dreamwalker.bloodbornedw.tool;

import dev.dreamwalker.bloodbornerp.mob.RpMobEntity;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

/** Optional server-side declarations of addon actors usable by the Stage Director's Wand. */
final class StageDirectorActors {
    private static final String METADATA_KEY = "dreamwalker:stage_director_actors";
    private static final Map<Identifier, String> ACTORS = loadActors();

    private StageDirectorActors() {}

    static boolean supports(Entity entity) {
        if (!(entity instanceof RpMobEntity actor) || entity.isRemoved()) return false;
        String assetId = ACTORS.get(Registries.ENTITY_TYPE.getId(actor.getType()));
        return assetId != null && assetId.equals(actor.assetId());
    }

    private static Map<Identifier, String> loadActors() {
        Map<Identifier, String> actors = new HashMap<>();
        for (var container : FabricLoader.getInstance().getAllMods()) {
            var metadata = container.getMetadata();
            var declaration = metadata.getCustomValue(METADATA_KEY);
            if (declaration == null || declaration.getType() != CustomValue.CvType.OBJECT) continue;

            for (var entry : declaration.getAsObject()) {
                Identifier type = Identifier.tryParse(entry.getKey());
                if (type == null || !type.getNamespace().equals(metadata.getId())
                        || entry.getValue().getType() != CustomValue.CvType.STRING) continue;
                Identifier asset = Identifier.tryParse(entry.getValue().getAsString());
                if (asset != null) actors.put(type, asset.toString());
            }
        }
        return Map.copyOf(actors);
    }
}
