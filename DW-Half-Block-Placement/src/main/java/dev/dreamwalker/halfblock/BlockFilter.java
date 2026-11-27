package dev.dreamwalker.halfblock;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EmptyBlockView;

/** Conservative, explicitly reviewed block and artwork variants. */
public final class BlockFilter {
    private static final Set<String> BLOCKS = new HashSet<>();
    private static final Map<String, Set<Integer>> VARIANTS = new HashMap<>();
    static {
        try (var in = BlockFilter.class.getResourceAsStream("/assets/dw_half_block_placement/allowlist.json")) {
            if (in == null) throw new IllegalStateException("Missing half-block allowlist");
            JsonObject data = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            data.getAsJsonArray("blocks").forEach(v -> BLOCKS.add(v.getAsString()));
            data.getAsJsonObject("variants").entrySet().forEach(entry -> {
                Set<Integer> values = new HashSet<>();
                entry.getValue().getAsJsonArray().forEach(v -> values.add(v.getAsInt()));
                VARIANTS.put(entry.getKey(), values);
            });
        } catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }
    private BlockFilter() {}

    public static BlockState state(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item) || stack.getSubNbt("BlockEntityTag") != null) return null;
        String id = Registries.BLOCK.getId(item.getBlock()).toString();
        NbtCompound tag = stack.getNbt();
        if (tag != null && (tag.contains("DwDiagonalCube") || tag.contains("CompositePayload") || tag.contains("ImportedArtShift"))) return null;
        BlockState state = item.getBlock().getDefaultState();
        NbtCompound art = stack.getSubNbt("BlockStateTag");
        if (VARIANTS.containsKey(id)) {
            int variant;
            try {
                variant = art != null && art.contains("variant", 8) ? Integer.parseInt(art.getString("variant")) : 0;
                variant += 16 * (art != null && art.contains("art_bank", 8) ? Integer.parseInt(art.getString("art_bank")) : 0);
            } catch (NumberFormatException e) { return null; }
            if (!VARIANTS.get(id).contains(variant)) return null;
            if (art != null && ("true".equals(art.getString("open")) || "true".equals(art.getString("waterlogged")) || art.contains("imported_rotation_delta"))) return null;
            if (art != null) for (String key : new String[]{"variant", "art_bank", "profile"}) {
                Property<?> property = state.getBlock().getStateManager().getProperty(key);
                if (property != null && art.contains(key, 8)) {
                    state = apply(state, property, art.getString(key));
                    if (state == null) return null;
                } else if (property == null && art.contains(key, 8) && !"0".equals(art.getString(key))) return null;
            }
            Property<?> compact = state.getBlock().getStateManager().getProperty("compact");
            if (compact == null || (state = apply(state, compact, "true")) == null) return null;
        } else if (!BLOCKS.contains(id) || art != null) {
            return null;
        }
        if (!Block.isShapeFullCube(state.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN, ShapeContext.absent()))
                || !Block.isShapeFullCube(state.getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN))) return null;
        return state;
    }
    static BlockState placementState(ItemStack stack, float yaw) {
        BlockState state = state(stack);
        if (state == null || !VARIANTS.containsKey(Registries.BLOCK.getId(state.getBlock()).toString())) return state;
        Property<?> rotation = state.getBlock().getStateManager().getProperty("rotation");
        int cardinal = Math.floorMod(Math.round(yaw / 90), 4) * 2;
        return rotation == null ? state : apply(state, rotation, Integer.toString(cardinal));
    }

    private static <T extends Comparable<T>> BlockState apply(BlockState state, Property<T> property, String value) {
        return property.parse(value).map(v -> state.with(property, v)).orElse(null);
    }
}
