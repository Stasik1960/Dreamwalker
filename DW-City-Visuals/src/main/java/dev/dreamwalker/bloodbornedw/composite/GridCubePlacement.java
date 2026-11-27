package dev.dreamwalker.bloodbornedw.composite;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EmptyBlockView;

/** The compact palette already contains the reviewed collision shapes for these poses. */
public final class GridCubePlacement {
    private static final String DIAGONAL = "DwDiagonalCube";
    private static final String STATE_TAG = "BlockStateTag";

    private GridCubePlacement() {}

    private static BlockState artState(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item) || !(item.getBlock() instanceof ImportedCompactBlock block)
                || block.spec.openable || stack.getSubNbt("BlockEntityTag") != null) return null;
        NbtCompound data = stack.getNbt();
        if (data != null && (data.contains(ImportedTypeAliases.SHIFT_ART_KEY) || data.contains("CompositePayload"))) return null;

        BlockState state = block.getDefaultState();
        NbtCompound art = stack.getSubNbt(STATE_TAG);
        if (art != null) {
            if ("true".equals(art.getString("open")) || "true".equals(art.getString("waterlogged"))
                    || art.contains("imported_rotation_delta")) return null;
            for (Property<?> property : state.getProperties()) {
                if (art.contains(property.getName(), 8)
                        && (property == CompositeRootBlock.VARIANT || property.getName().equals("art_bank") || property == CompositeRootBlock.PROFILE)) {
                    state = apply(state, property, art.getString(property.getName()));
                }
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState apply(BlockState state, Property<T> property, String value) {
        return property.parse(value).map(parsed -> state.with(property, parsed)).orElse(state);
    }

    public static boolean isCube(BlockState state) {
        if (!(state.getBlock() instanceof ImportedCompactBlock block) || block.spec.openable) return false;
        if (ImportedSourcePartsV127.part(block, ImportedArtworkBlock.variant(state))) return false;

        BlockState compact = state.with(ImportedCompactBlock.COMPACT, true);
        for (int rotation = 0; rotation < 8; rotation += 2) {
            BlockState pose = compact.with(CompositeRootBlock.ROTATION, rotation);
            if (!ImportedCompactBlock.compact(pose)
                    || !Block.isShapeFullCube(pose.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN, ShapeContext.absent()))
                    || !Block.isShapeFullCube(pose.getOutlineShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN))) return false;
        }
        return true;
    }

    public static boolean isCube(ItemStack stack) {
        BlockState state = artState(stack);
        return state != null && isCube(state);
    }

    public static boolean diagonal(ItemStack stack) {
        NbtCompound tag = stack.getNbt();
        return tag != null && tag.getBoolean(DIAGONAL) && isCube(stack);
    }

    public static ItemStack prepare(ItemStack stack) {
        if (!isCube(stack)) return stack;
        NbtCompound art = stack.getSubNbt(STATE_TAG);
        if (art != null && "true".equals(art.getString("compact"))) return stack;
        ItemStack copy = stack.copy();
        copy.getOrCreateSubNbt(STATE_TAG).putString("compact", "true");
        return copy;
    }

    public static ItemStack diagonalVariant(ItemStack stack) {
        ItemStack angled = stack.copy();
        angled.getOrCreateNbt().putBoolean(DIAGONAL, true);
        angled.setCustomName(stack.getName().copy().append(Text.literal(" · 45°")));
        return angled;
    }

    private static String form(BlockState state) {
        return Registries.BLOCK.getId(state.getBlock()) + "|" + ImportedArtworkBlock.variant(state)
                + "|" + state.get(CompositeRootBlock.PROFILE);
    }

    public static List<ItemStack> catalogueAdditions(List<ItemStack> existing) {
        Set<String> offered = new HashSet<>();
        Set<Block> expanded = new HashSet<>();
        Set<String> offeredDiagonals = new HashSet<>();
        List<ItemStack> newCubes = new ArrayList<>();
        List<ItemStack> angled = new ArrayList<>();
        for (ItemStack stack : existing) {
            BlockState state = artState(stack);
            if (state == null || !isCube(state)) continue;
            if (diagonal(stack)) offeredDiagonals.add(form(state));
            else offered.add(form(state));
        }
        for (ItemStack template : existing) {
            BlockState base = artState(template);
            if (base == null || !isCube(base) || diagonal(template)) continue;
            if (offeredDiagonals.add(form(base))) angled.add(diagonalVariant(template));
            if (!expanded.add(base.getBlock())) continue;
            ImportedCompactBlock block = (ImportedCompactBlock) base.getBlock();
            for (int pose = 0; pose < block.spec.variants.size(); pose++) {
                ItemStack stack = template.copy();
                NbtCompound art = stack.getOrCreateSubNbt(STATE_TAG);
                art.putString("variant", Integer.toString(pose % 16));
                if (pose >= 16) art.putString("art_bank", Integer.toString(pose / 16));
                else art.remove("art_bank");
                BlockState state = artState(stack);
                if (state == null || ImportedArtworkBlock.variant(state) != pose || !isCube(state)
                        || !offered.add(form(state))) continue;
                stack.removeCustomName();
                stack.getOrCreateNbt().putInt(ImportedTypeAliases.VERSION_KEY, ImportedTypeAliases.VERSION);
                newCubes.add(stack);
                if (offeredDiagonals.add(form(state))) angled.add(diagonalVariant(stack));
            }
        }
        newCubes.addAll(angled);
        return newCubes;
    }
}
