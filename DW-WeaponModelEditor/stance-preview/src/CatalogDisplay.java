package stance;

import handmadeguns.items.guns.HMGItem_Unified_Guns;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

public final class CatalogDisplay {
    public static boolean holding() {
        Minecraft mc = Minecraft.func_71410_x();
        return mc.field_71439_g != null && Sample.selected(mc.field_71439_g.func_70694_bm());
    }
    public static ItemStack hudStack(ItemStack stack) { return Sample.selected(stack) ? null : stack; }
    // The original parts renderer chooses the idle pose from a round count.
    // Supply the non-empty pose only to rendering. The actual item has no ammunition.
    public static int visualReloadTime(HMGItem_Unified_Guns gun, ItemStack stack) {
        if (Sample.selected(stack) && stack.func_77978_p() != null && stack.func_77978_p().func_74767_n("DWActionReload"))
            return Math.max(1,stack.func_77978_p().func_74762_e(Actions.DURATION));
        return gun.reloadTime(stack);
    }
    public static int visualRounds(HMGItem_Unified_Guns gun, ItemStack stack) {
        return Sample.selected(stack) ? 1 : gun.remain_Bullet(stack);
    }
}
