package dev.dreamwalker.halfblock.client;

import java.util.List;
import java.util.function.Supplier;

import dev.dreamwalker.halfblock.OffsetCellEntity;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.rendering.data.v1.RenderAttachedBlockView;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;

/** Emits saved block models while the containing chunk is rebuilt. */
public final class OffsetCellModel extends ForwardingBakedModel {
    public OffsetCellModel(BakedModel wrapped) {
        this.wrapped = wrapped;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockRenderView view, BlockState state, BlockPos pos,
                               Supplier<Random> randomSupplier, RenderContext context) {
        if (!(view instanceof RenderAttachedBlockView attached)) return;
        Object data = attached.getBlockEntityRenderAttachment(pos);
        if (!(data instanceof List<?> entries)) return;
        for (Object value : entries) {
            if (!(value instanceof OffsetCellEntity.RenderEntry entry)) continue;
            BlockState original = entry.state();
            BakedModel model = MinecraftClient.getInstance().getBlockRenderManager().getModel(original);
            context.pushTransform(quad -> {
                quad.cullFace(null);
                var renderer = RendererAccess.INSTANCE.getRenderer();
                if (renderer != null) {
                    quad.material(renderer.materialFinder().copyFrom(quad.material()).blendMode(BlendMode.CUTOUT).find());
                }
                int tintIndex = quad.colorIndex();
                int tint = tintIndex < 0 ? -1 : MinecraftClient.getInstance().getBlockColors()
                        .getColor(original, view, pos, tintIndex);
                for (int i = 0; i < 4; i++) {
                    quad.pos(i, quad.x(i), quad.y(i) + entry.yOffset(), quad.z(i));
                    if (tintIndex >= 0) {
                        int color = quad.color(i);
                        int r = ((color >> 16 & 255) * (tint >> 16 & 255)) / 255;
                        int g = ((color >> 8 & 255) * (tint >> 8 & 255)) / 255;
                        int b = ((color & 255) * (tint & 255)) / 255;
                        quad.color(i, (color & 0xff000000) | (r << 16) | (g << 8) | b);
                    }
                }
                quad.colorIndex(-1);
                return true;
            });
            try {
                model.emitBlockQuads(view, original, pos, randomSupplier, context);
            } finally {
                context.popTransform();
            }
        }
    }
}
