package dev.dreamwalker.bloodbornedw.building.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.dreamwalker.bloodbornedw.composite.BuildingNeighbors;
import net.minecraft.block.BlockState;
import net.minecraft.entity.decoration.AbstractDecorationEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractDecorationEntity.class)
public abstract class PaintingSupportMixin {
    @ModifyExpressionValue(method = "canStayAttached", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/block/BlockState;isSolid()Z"))
    private boolean dreamwalker$allowFullFacePaintingSupport(boolean vanilla,
            @Local BlockState supportState, @Local BlockPos.Mutable supportPos) {
        if (vanilla || !BuildingNeighbors.dreamWalker(supportState)
                || !((Object) this instanceof PaintingEntity painting)) return vanilla;
        World world = painting.getWorld();
        return BuildingNeighbors.fullFace(supportState, world, supportPos, painting.getHorizontalFacing());
    }
}
