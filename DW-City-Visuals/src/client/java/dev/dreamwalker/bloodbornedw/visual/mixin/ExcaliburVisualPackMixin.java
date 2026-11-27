package dev.dreamwalker.bloodbornedw.visual.mixin;

import dev.dreamwalker.bloodbornedw.visual.ExcaliburVisualPack;
import net.minecraft.resource.ResourcePack;
import net.minecraft.resource.ResourcePackProfile;
import net.minecraft.resource.ResourcePackSource;
import net.minecraft.resource.ZipResourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResourcePackProfile.class)
public abstract class ExcaliburVisualPackMixin {
    @Shadow public abstract String getName();
    @Shadow public abstract ResourcePackSource getSource();

    @Inject(method = "createResourcePack", at = @At("RETURN"), cancellable = true)
    private void dw$selectExcaliburPalette(CallbackInfoReturnable<ResourcePack> cir) {
        ResourcePack base = cir.getReturnValue();
        if (getSource() != ResourcePackSource.NONE || !getName().startsWith("file/")
                || !(base instanceof ZipResourcePack)) {
            return;
        }

        ResourcePack selected = ExcaliburVisualPack.select(base);
        if (selected != base) cir.setReturnValue(selected);
    }
}
