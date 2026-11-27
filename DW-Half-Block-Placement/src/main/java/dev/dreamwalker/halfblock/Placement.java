package dev.dreamwalker.halfblock;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/** Server-authoritative insertion/removal of the two halves of an offset cube. */
public final class Placement {
    private static final Set<ServerPlayerEntity> ENABLED = Collections.newSetFromMap(new WeakHashMap<>());
    private Placement() {}
    public static void setEnabled(ServerPlayerEntity player, boolean enabled) {
        if (enabled) {
            ENABLED.add(player);
        } else {
            ENABLED.remove(player);
        }
    }
    static void copyMode(ServerPlayerEntity original, ServerPlayerEntity replacement) {
        if (ENABLED.remove(original)) ENABLED.add(replacement);
    }

    private record Cell(OffsetCellEntity.Part lower, OffsetCellEntity.Part upper) {}
    private static Cell read(World world, BlockPos pos) {
        OffsetCellEntity cell = OffsetCellEntity.get(world, pos);
        if (cell != null) return new Cell(cell.lower(), cell.upper());
        BlockState state = world.getBlockState(pos);
        if (state.isAir()) return new Cell(null, null);
        if (state.getBlock() instanceof SlabBlock && !state.get(SlabBlock.WATERLOGGED)
                && Registries.BLOCK.getId(state.getBlock()).getNamespace().equals("minecraft")) {
            SlabType type = state.get(SlabBlock.TYPE);
            OffsetCellEntity.Part part = new OffsetCellEntity.Part(state, 0);
            if (type == SlabType.BOTTOM) return new Cell(part, null);
            if (type == SlabType.TOP) return new Cell(null, part);
        }
        return null;
    }
    private static BlockHitResult ray(ServerPlayerEntity player) {
        HitResult hit = player.raycast(player.isCreative() ? 5.0 : 4.5, 1.0f, false);
        return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block : null;
    }
    private static boolean isHalfSurface(BlockHitResult hit) {
        return hit != null && hit.getType() == HitResult.Type.BLOCK
                && hit.getSide().getAxis() == Direction.Axis.Y
                && Math.abs(hit.getPos().y - hit.getBlockPos().getY() - 0.5) < 0.001;
    }

    public static boolean useServerPlacement(World world, BlockHitResult hit, ItemStack stack) {
        if (!isHalfSurface(hit)) return false;
        Cell cell = read(world, hit.getBlockPos());
        if (cell == null) return false;
        boolean above = hit.getSide() == Direction.UP;
        return (above ? cell.lower() != null && cell.upper() == null : cell.upper() != null && cell.lower() == null)
                && BlockFilter.state(stack) != null;
    }

    private static boolean write(World world, BlockPos pos, Cell cell) {
        return OffsetCellEntity.set(world, pos, cell.lower(), cell.upper());
    }
    public static ActionResult use(PlayerEntity user, World world, Hand hand, BlockHitResult supplied) {
        if (!(user instanceof ServerPlayerEntity player) || world.isClient || !ENABLED.contains(player)) return ActionResult.PASS;
        ItemStack stack = player.getStackInHand(hand);
        BlockState state = BlockFilter.placementState(stack, player.getYaw());
        if (state == null) return ActionResult.PASS;
        if (!isHalfSurface(supplied)) return ActionResult.PASS;
        BlockHitResult hit = ray(player);
        if (!isHalfSurface(hit) || !supplied.getBlockPos().equals(hit.getBlockPos())
                || supplied.getSide() != hit.getSide()) return ActionResult.FAIL;
        Direction side = hit.getSide();
        BlockPos sharedPos = hit.getBlockPos();
        Cell shared = read(world, sharedPos);
        if (shared == null) return ActionResult.PASS;
        boolean above = side == Direction.UP;
        OffsetCellEntity.Part base = above ? shared.lower() : shared.upper();
        if (base == null || (above ? shared.upper() : shared.lower()) != null) return ActionResult.PASS;
        BlockPos anchorPos = sharedPos.offset(side);
        Cell anchor = read(world, anchorPos);
        if (anchor == null || (above ? anchor.lower() : anchor.upper()) != null) return ActionResult.FAIL;
        if (player.isSpectator() || !player.getAbilities().allowModifyWorld
                || !HalfBlockMod.canEdit(world, player, sharedPos) || !HalfBlockMod.canEdit(world, player, anchorPos)) return ActionResult.FAIL;
        Box volume = above ? new Box(sharedPos.getX(), sharedPos.getY()+0.5, sharedPos.getZ(), sharedPos.getX()+1, sharedPos.getY()+1.5, sharedPos.getZ()+1)
            : new Box(sharedPos.getX(), sharedPos.getY()-0.5, sharedPos.getZ(), sharedPos.getX()+1, sharedPos.getY()+0.5, sharedPos.getZ()+1);
        if (!world.isSpaceEmpty(null, volume)) return ActionResult.FAIL;
        OffsetCellEntity.Part root = new OffsetCellEntity.Part(state, 0);
        OffsetCellEntity.Part guest = new OffsetCellEntity.Part(state, above ? 1 : -1);
        Cell newShared = above ? new Cell(shared.lower(), guest) : new Cell(guest, shared.upper());
        Cell newAnchor = above ? new Cell(root, anchor.upper()) : new Cell(anchor.lower(), root);
        if (!write(world, anchorPos, newAnchor)) return ActionResult.FAIL;
        if (!write(world, sharedPos, newShared)) {
            write(world, anchorPos, anchor);
            return ActionResult.FAIL;
        }
        if (!player.isCreative()) stack.decrement(1);
        return ActionResult.SUCCESS;
    }

    private static boolean hitsUpper(BlockHitResult hit, BlockPos pos) {
        double height = hit.getPos().y - pos.getY();
        return height > 0.500001 || Math.abs(height - 0.5) <= 0.000001 && hit.getSide() == Direction.DOWN;
    }

    public static BlockState targetState(PlayerEntity player, OffsetCellEntity cell, BlockPos pos) {
        if (!(player.raycast(player.isCreative() ? 5.0 : 4.5, 1.0f, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) return null;
        var part = hitsUpper(hit, pos) ? cell.upper() : cell.lower();
        return part == null ? null : part.state();
    }

    /** A null result leaves the native block-breaking path in charge. */
    public static Boolean breakAt(ServerPlayerEntity player, BlockPos pos) {
        ServerWorld world = player.getServerWorld();
        OffsetCellEntity entity = OffsetCellEntity.get(world, pos);
        if (entity == null) return null;
        BlockHitResult hit = ray(player);
        if (hit == null || !pos.equals(hit.getBlockPos()) || !HalfBlockMod.canEdit(world, player, pos)) return false;
        Cell cell = new Cell(entity.lower(), entity.upper());
        boolean upper = hitsUpper(hit, pos);
        OffsetCellEntity.Part selected = upper ? cell.upper() : cell.lower();
        if (selected == null) return false;

        BlockState original = selected.state();
        ItemStack tool = player.getMainHandStack();
        if (!tool.getItem().canMine(original, world, pos, player)) return false;
        BlockPos otherPos = null;
        Cell other = null;
        Cell otherRest = null;
        if (!(original.getBlock() instanceof SlabBlock)) {
            BlockPos anchorPos = pos.up(selected.anchorOffset());
            otherPos = selected.anchorOffset() != 0 ? anchorPos : pos.up(upper ? 1 : -1);
            if (!HalfBlockMod.canEdit(world, player, otherPos)) return false;
            other = read(world, otherPos);
            if (other == null) return false;
            boolean otherUpper = otherPos.getY() < pos.getY();
            OffsetCellEntity.Part partner = otherUpper ? other.upper() : other.lower();
            if (partner == null || partner.state() != original || !otherPos.up(partner.anchorOffset()).equals(anchorPos)) {
                return false;
            }
            otherRest = otherUpper ? new Cell(other.lower(), null) : new Cell(null, other.upper());
        }
        if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(world, player, pos, original, null)) {
            return false;
        }

        Cell rest = upper ? new Cell(cell.lower(), null) : new Cell(null, cell.upper());
        if (otherPos != null && !write(world, otherPos, otherRest)) return false;
        if (!write(world, pos, rest)) {
            if (otherPos != null) write(world, otherPos, other);
            return false;
        }
        if (!player.isCreative()) {
            ItemStack lootTool = tool.copy();
            boolean harvest = player.canHarvest(original);
            tool.postMine(world, original, pos, player);
            if (harvest) Block.dropStacks(original, world, pos, null, player, lootTool);
        }
        world.syncWorldEvent(player, net.minecraft.world.WorldEvents.BLOCK_BROKEN, pos, Block.getRawIdFromState(original));
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(world, player, pos, original, null);
        return true;
    }
}
