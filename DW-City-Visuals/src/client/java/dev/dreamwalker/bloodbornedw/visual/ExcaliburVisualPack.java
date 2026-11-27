package dev.dreamwalker.bloodbornedw.visual;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resource.InputSupplier;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.metadata.ResourceMetadataReader;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Selects the optional ALT textures inside an enabled Excalibur ZIP. */
public final class ExcaliburVisualPack implements ResourcePack {
    private static final Logger LOG = LoggerFactory.getLogger("dw-city-visuals");
    private static final String MANIFEST = "dw_visual_profiles.json";
    private static final String MINECRAFT_ASSETS = "assets/minecraft/";
    private static final int MAX_MANIFEST_BYTES = 64 * 1024;

    private final ResourcePack base;
    private final Map<Identifier, InputSupplier<InputStream>> altTextures;

    private ExcaliburVisualPack(ResourcePack base, Map<Identifier, InputSupplier<InputStream>> altTextures) {
        this.base = base;
        this.altTextures = Map.copyOf(altTextures);
    }

    public static ResourcePack select(ResourcePack base) {
        // The city pack and Excalibur must read the same mode for this resource load.
        if (!CityVisualClient.packSnapshot()) return base;
        InputSupplier<InputStream> manifest = base.openRoot(MANIFEST);
        if (manifest == null) return base;

        try (InputStream input = manifest.get()) {
            Map<Identifier, InputSupplier<InputStream>> replacements = readAltTextures(base, input);
            LOG.debug("Using {} ALT textures from {}", replacements.size(), base.getName());
            return new ExcaliburVisualPack(base, replacements);
        } catch (IOException | RuntimeException failure) {
            LOG.warn("Could not load the ALT palette from {}; using its base palette", base.getName(), failure);
            return base;
        }
    }

    private static Map<Identifier, InputSupplier<InputStream>> readAltTextures(ResourcePack base, InputStream input)
            throws IOException {
        byte[] bytes = input.readNBytes(MAX_MANIFEST_BYTES + 1);
        if (bytes.length > MAX_MANIFEST_BYTES) throw new IOException("Palette manifest is too large");
        JsonObject manifest = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonElement schema = manifest.get("schema");
        JsonElement alt = manifest.get("alt");
        if (schema == null || !schema.isJsonPrimitive() || !schema.getAsJsonPrimitive().isNumber()
                || !"1".equals(schema.getAsString()) || alt == null || !alt.isJsonArray()) {
            throw new IOException("Invalid palette manifest");
        }

        Map<Identifier, InputSupplier<InputStream>> replacements = new HashMap<>();
        for (JsonElement entry : alt.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IOException("Expected a texture path in the ALT palette");
            }
            String path = entry.getAsString();
            Identifier id = textureId(path);
            if (id == null) throw new IOException("Invalid ALT texture path: " + path);

            InputSupplier<InputStream> texture = base.openRoot(("dw_visual_profiles/alt/" + path).split("/"));
            if (texture == null || base.open(ResourceType.CLIENT_RESOURCES, id) == null) {
                throw new IOException("Missing ALT or base texture: " + path);
            }
            if (replacements.putIfAbsent(id, texture) != null) {
                throw new IOException("Duplicate ALT texture path: " + path);
            }
        }
        return replacements;
    }

    private static Identifier textureId(String path) {
        if (!path.startsWith(MINECRAFT_ASSETS) || !path.endsWith(".png")
                || path.contains("..") || path.contains("//") || path.contains("/./")) {
            return null;
        }
        String texturePath = path.substring(MINECRAFT_ASSETS.length());
        if (!texturePath.startsWith("textures/block/") && !texturePath.startsWith("optifine/ctm/")) {
            return null;
        }
        return Identifier.tryParse("minecraft:" + texturePath);
    }

    @Override
    public InputSupplier<InputStream> open(ResourceType type, Identifier id) {
        if (type == ResourceType.CLIENT_RESOURCES) {
            InputSupplier<InputStream> texture = altTextures.get(id);
            if (texture != null) return texture;
        }
        return base.open(type, id);
    }

    @Override
    public void findResources(ResourceType type, String namespace, String prefix, ResultConsumer consumer) {
        if (type == ResourceType.CLIENT_RESOURCES && namespace.equals("minecraft")) {
            // ALT is a replacement set. Keep enumeration in the pack's original namespace.
            base.findResources(type, namespace, prefix,
                    (id, texture) -> consumer.accept(id, altTextures.getOrDefault(id, texture)));
        } else {
            base.findResources(type, namespace, prefix, consumer);
        }
    }

    @Override
    public InputSupplier<InputStream> openRoot(String... segments) {
        return base.openRoot(segments);
    }

    @Override
    public Set<String> getNamespaces(ResourceType type) {
        return base.getNamespaces(type);
    }

    @Override
    public <T> T parseMetadata(ResourceMetadataReader<T> reader) throws IOException {
        return base.parseMetadata(reader);
    }

    @Override
    public String getName() {
        return base.getName();
    }

    @Override
    public boolean isAlwaysStable() {
        return base.isAlwaysStable();
    }

    @Override
    public void close() {
        base.close();
    }
}
