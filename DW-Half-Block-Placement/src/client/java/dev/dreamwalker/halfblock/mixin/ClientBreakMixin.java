package dev.dreamwalker.halfblock.mixin;

import dev.dreamwalker.halfblock.HalfBlockMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientBreakMixin {
    @Shadow @Final private MinecraftClient client;

    @Inject(method = "breakBlock", at = @At("HEAD"), cancellable = true)
    private void deferWholeCellRemoval(BlockPos pos, CallbackInfoReturnable<Boolean> callback) {
        if (client.world != null && client.world.getBlockState(pos).isOf(HalfBlockMod.CELL)) {
            // Wait for the server to identify and remove the targeted half.
            callback.setReturnValue(true);
        }
    }
}
