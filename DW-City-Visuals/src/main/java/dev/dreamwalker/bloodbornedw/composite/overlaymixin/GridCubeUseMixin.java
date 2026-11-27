package dev.dreamwalker.bloodbornedw.composite.overlaymixin;

import dev.dreamwalker.bloodbornedw.composite.GridCubePlacement;
import dev.dreamwalker.bloodbornedw.composite.ImportedCompactBlock;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ImportedCompactBlock.class)
abstract class GridCubeUseMixin {
    @Inject(method = "onUse", at = @At("HEAD"), cancellable = true)
    private void dw$useSelectedCubeVariant(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                           Hand hand, BlockHitResult hit, CallbackInfoReturnable<ActionResult> cir) {
        if (ImportedCompactBlock.compact(state) && player.isSneaking() && player.getStackInHand(hand).isEmpty()
                && GridCubePlacement.isCube(state)) cir.setReturnValue(ActionResult.PASS);
    }
}
