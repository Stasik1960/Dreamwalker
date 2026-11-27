package dev.dreamwalker.halfblock;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.rendering.data.v1.RenderAttachmentBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.server.world.ServerWorld;

public final class OffsetCellEntity extends BlockEntity implements RenderAttachmentBlockEntity {
    public record Part(BlockState state, int anchorOffset) {
        public Part {
            if (anchorOffset < -1 || anchorOffset > 1) throw new IllegalArgumentException("Invalid anchor offset");
        }
    }

    public record RenderEntry(BlockState state, float yOffset) {}

    private record Contents(Part lower, Part upper, List<RenderEntry> entries) {
        static Contents of(Part lower, Part upper) {
            List<RenderEntry> entries = new ArrayList<>(2);
            addEntry(entries, lower, -0.5f);
            addEntry(entries, upper, 0.5f);
            return new Contents(lower, upper, List.copyOf(entries));
        }

        private static void addEntry(List<RenderEntry> entries, Part part, float offset) {
            if (part != null && part.anchorOffset() == 0) {
                entries.add(new RenderEntry(part.state(), part.state().getBlock() instanceof SlabBlock ? 0 : offset));
            }
        }
    }

    private volatile Contents contents = Contents.of(null, null);

    public OffsetCellEntity(BlockPos pos, BlockState state) {
        super(HalfBlockMod.CELL_ENTITY, pos, state);
    }

    public Part lower() { return contents.lower(); }
    public Part upper() { return contents.upper(); }

    public void setParts(Part lower, Part upper) {
        contents = Contents.of(lower, upper);
        markDirty();
        if (world instanceof ServerWorld server) server.getChunkManager().markForUpdate(pos);
        refreshRender();
    }

    private void refreshRender() {
        if (world != null) {
            BlockState state = getCachedState();
            world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
        }
    }

    public List<RenderEntry> renderEntries() {
        return contents.entries();
    }

    @Override
    public Object getRenderAttachmentData() {
        return renderEntries();
    }

    public static OffsetCellEntity get(World world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof OffsetCellEntity cell ? cell : null;
    }

    public static boolean set(World world, BlockPos pos, Part lower, Part upper) {
        Part onlyPart = lower == null ? upper : upper == null ? lower : null;
        BlockState next = HalfBlockMod.CELL.getDefaultState();
        if (lower == null && upper == null) {
            next = Blocks.AIR.getDefaultState();
        } else if (onlyPart != null && onlyPart.state().getBlock() instanceof SlabBlock) {
            next = onlyPart.state();
        }
        if (world.getBlockState(pos) != next && !world.setBlockState(pos, next, Block.NOTIFY_LISTENERS | Block.FORCE_STATE)) {
            return false;
        }
        if (!next.isOf(HalfBlockMod.CELL)) return true;
        OffsetCellEntity cell = get(world, pos);
        if (cell == null) return false;
        cell.setParts(lower, upper);
        return true;
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        Contents value = contents;
        writePart(nbt, "Lower", value.lower());
        writePart(nbt, "Upper", value.upper());
    }

    private static void writePart(NbtCompound nbt, String key, Part part) {
        if (part == null) return;
        NbtCompound value = new NbtCompound();
        value.put("State", NbtHelper.fromBlockState(part.state()));
        value.putByte("AnchorOffset", (byte) part.anchorOffset());
        nbt.put(key, value);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        contents = Contents.of(readPart(nbt, "Lower"), readPart(nbt, "Upper"));
        if (world != null && world.isClient) refreshRender();
    }

    private static Part readPart(NbtCompound nbt, String key) {
        if (!nbt.contains(key, 10)) return null;
        NbtCompound value = nbt.getCompound(key);
        BlockState state = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), value.getCompound("State"));
        int offset = value.getByte("AnchorOffset");
        if (state.isAir() || state.isOf(HalfBlockMod.CELL) || offset < -1 || offset > 1) return null;
        return new Part(state, offset);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return createNbt();
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }
}
