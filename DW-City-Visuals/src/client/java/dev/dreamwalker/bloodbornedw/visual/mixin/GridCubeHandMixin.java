package dev.dreamwalker.bloodbornedw.visual.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.dreamwalker.bloodbornedw.composite.GridCubePlacement;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemRenderer.class)
public abstract class GridCubeHandMixin {
    @WrapOperation(method = "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;IILnet/minecraft/client/render/model/BakedModel;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/model/json/Transformation;apply(ZLnet/minecraft/client/util/math/MatrixStack;)V"))
    private void dw$fitGridCubeInHand(Transformation transform, boolean leftHand, MatrixStack matrices,
                                     Operation<Void> original, ItemStack stack, ModelTransformationMode mode) {
        boolean held = mode.isFirstPerson() || mode == ModelTransformationMode.THIRD_PERSON_LEFT_HAND
                || mode == ModelTransformationMode.THIRD_PERSON_RIGHT_HAND;
        if (held && GridCubePlacement.isCube(stack) && !GridCubePlacement.diagonal(stack)) {
            ItemRenderer renderer = (ItemRenderer) (Object) this;
            Transformation vanilla = renderer.getModels().getModel(Items.STONE).getTransformation().getTransformation(mode);
            original.call(vanilla, leftHand, matrices);
            // CompositeClient fits its preview to 0.85 of a unit; restore the vanilla hand footprint.
            float inversePreviewScale = 1.0F / 0.85F;
            matrices.scale(inversePreviewScale, inversePreviewScale, inversePreviewScale);
        } else {
            original.call(transform, leftHand, matrices);
        }
    }
}
