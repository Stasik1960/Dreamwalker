package dev.dreamwalker.bloodbornedw.composite.overlaymixin;

import dev.dreamwalker.bloodbornedw.composite.CompositeRootBlock;
import dev.dreamwalker.bloodbornedw.composite.GridCubePlacement;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CompositeRootBlock.class, remap = false)
abstract class GridCubeArtMixin {
    @Inject(method = "art", at = @At("RETURN"), cancellable = true)
    private void dw$pickDiagonalCube(BlockState state, NbtCompound payload, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack stack = cir.getReturnValue();
        if ((state.get(CompositeRootBlock.ROTATION) & 1) != 0 && GridCubePlacement.isCube(stack)
                && !GridCubePlacement.diagonal(stack)) cir.setReturnValue(GridCubePlacement.diagonalVariant(stack));
    }
}
