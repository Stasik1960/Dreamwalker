package dev.dreamwalker.halfblock;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HalfBlockMod implements ModInitializer {
    public static final String ID = "dw_half_block_placement";
    private static final Logger LOGGER = LoggerFactory.getLogger(ID);
    private static final boolean TRACE = Boolean.getBoolean("dw.half-block-placement.trace");
    public static final Identifier TOGGLE = new Identifier(ID, "toggle");
    public static final Identifier MODE = new Identifier(ID, "mode");
    private static final Identifier CELL_ID = new Identifier(ID, "cell");

    public static final OffsetCellBlock CELL = Registry.register(Registries.BLOCK, CELL_ID,
            new OffsetCellBlock(AbstractBlock.Settings.copy(Blocks.STONE)
                    .nonOpaque().dynamicBounds().pistonBehavior(PistonBehavior.BLOCK)));
    public static final BlockEntityType<OffsetCellEntity> CELL_ENTITY = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, CELL_ID, BlockEntityType.Builder.create(OffsetCellEntity::new, CELL).build(null));

    private static boolean requireDreamWalkerPermissions;
    private static Method dreamWalkerPermission;

    @Override
    public void onInitialize() {
        requireDreamWalkerPermissions = FabricLoader.getInstance().isModLoaded("bloodborne_dw");
        if (requireDreamWalkerPermissions) {
            try {
                var type = Class.forName("dev.dreamwalker.bloodbornedw.architecture.BuildPermissions");
                dreamWalkerPermission = type.getMethod("canEdit", World.class, PlayerEntity.class, BlockPos.class);
            } catch (ReflectiveOperationException | LinkageError error) {
                LOGGER.error("DreamWalker build permissions are unavailable", error);
            }
        }
        UseBlockCallback.EVENT.register(Placement::use);
        ServerPlayerEvents.COPY_FROM.register((original, player, alive) -> Placement.copyMode(original, player));
        ServerPlayNetworking.registerGlobalReceiver(TOGGLE, (server, player, handler, buf, response) -> {
            int size = buf.readableBytes();
            if (TRACE) LOGGER.info("Received placement-mode request with {} bytes", size);
            if (size != 1) return;
            boolean enabled = buf.readBoolean();
            server.execute(() -> {
                boolean current = server.getPlayerManager().getPlayer(player.getUuid()) == player;
                if (TRACE) LOGGER.info("Placement mode request for active player: {}", current);
                if (!current) return;
                Placement.setEnabled(player, enabled);
                var packet = PacketByteBufs.create();
                packet.writeBoolean(enabled);
                ServerPlayNetworking.send(player, MODE, packet);
            });
        });
    }

    public static boolean canEdit(World world, PlayerEntity player, BlockPos pos) {
        if (!player.getAbilities().allowModifyWorld || player.isSpectator() || !world.isInBuildLimit(pos)
                || !world.getWorldBorder().contains(pos) || !world.isChunkLoaded(pos)
                || !world.canPlayerModifyAt(player, pos)) {
            return false;
        }
        if (!requireDreamWalkerPermissions) return true;
        try {
            return dreamWalkerPermission != null && (boolean) dreamWalkerPermission.invoke(null, world, player, pos);
        } catch (IllegalAccessException | InvocationTargetException error) {
            LOGGER.error("DreamWalker rejected a build-permission query", error);
            return false;
        }
    }
}
