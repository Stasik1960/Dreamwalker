package dev.dreamwalker.halfblock;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.loot.context.LootContextParameterSet;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

public final class OffsetCellBlock extends BlockWithEntity {
    private static final VoxelShape LOWER = Block.createCuboidShape(0, 0, 0, 16, 8, 16);
    private static final VoxelShape UPPER = Block.createCuboidShape(0, 8, 0, 16, 16, 16);

    OffsetCellBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new OffsetCellEntity(pos, state);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        if (!(world.getBlockEntity(pos) instanceof OffsetCellEntity cell)) return VoxelShapes.empty();
        if (cell.lower() == null) return cell.upper() == null ? VoxelShapes.empty() : UPPER;
        return cell.upper() == null ? LOWER : VoxelShapes.fullCube();
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return getOutlineShape(state, world, pos, context);
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState replacement, boolean moved) {
        if (!replacement.isOf(this) && !world.isClient) {
            scheduleValidation(world, pos.up());
            scheduleValidation(world, pos.down());
        }
        super.onStateReplaced(state, world, pos, replacement, moved);
    }

    private void scheduleValidation(World world, BlockPos pos) {
        if (world.isChunkLoaded(pos) && world.getBlockState(pos).isOf(this)) {
            world.scheduleBlockTick(pos, this, 1);
        }
    }

    @Override
    public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        OffsetCellEntity cell = OffsetCellEntity.get(world, pos);
        if (cell == null) return;
        var lower = validatedPart(world, pos, cell.lower(), true);
        var upper = validatedPart(world, pos, cell.upper(), false);
        if (lower != cell.lower() || upper != cell.upper()) OffsetCellEntity.set(world, pos, lower, upper);
    }

    private static OffsetCellEntity.Part validatedPart(World world, BlockPos pos, OffsetCellEntity.Part part, boolean lower) {
        if (part == null || part.state().getBlock() instanceof net.minecraft.block.SlabBlock) return part;
        int dy = lower ? -1 : 1;
        BlockPos neighbor = pos.up(dy);
        OffsetCellEntity other = OffsetCellEntity.get(world, neighbor);
        OffsetCellEntity.Part partner = other == null ? null : lower ? other.upper() : other.lower();
        if (partner == null || partner.state() != part.state()
                || partner.anchorOffset() != part.anchorOffset() - dy) return null;
        return part;
    }

    @Override
    public float calcBlockBreakingDelta(BlockState state, PlayerEntity player, BlockView world, BlockPos pos) {
        if (!(world.getBlockEntity(pos) instanceof OffsetCellEntity cell)) return 0;
        BlockState original = Placement.targetState(player, cell, pos);
        return original == null ? 0 : original.calcBlockBreakingDelta(player, world, pos);
    }

    @Override
    public List<ItemStack> getDroppedStacks(BlockState state, LootContextParameterSet.Builder builder) {
        return List.of();
    }
}
