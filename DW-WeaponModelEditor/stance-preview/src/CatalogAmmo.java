package stance;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import handmadeguns.items.HMGItemBullet_with_Internal_Bullet;
import handmadeguns.items.HMGItemCustomMagazine;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;

public final class CatalogAmmo {
    public static boolean selected(ItemStack stack) { return Sample.selected(stack); }

    // Leave placed/turret guns and non-player entities under the original mod's control.
    public static boolean playerItem(ItemStack stack, Entity owner) {
        if (!(owner instanceof EntityPlayer) || !selected(stack)) return false;
        if (stack.func_77978_p() == null)
            ((HMGItem_Unified_Guns)stack.func_77973_b()).checkTags(stack);
        net.minecraft.nbt.NBTTagCompound tag=stack.func_77978_p();
        // Converted saves may contain a paused native reload/cock. Only the
        // temporary stack used by the renderer should carry an active HMG state.
        if (tag.func_74767_n("IsReloading")) tag.func_74757_a("IsReloading",false);
        if (tag.func_74762_e("CockingTime")!=0) tag.func_74768_a("CockingTime",0);
        if (tag.func_74771_c("Bolt")!=0) tag.func_74774_a("Bolt",(byte)0);
        if (!tag.func_74767_n("Recoiled")) tag.func_74757_a("Recoiled",true);
        return true;
    }
    public static boolean roleplayProjectile(Entity source) { return source instanceof ActionProjectile; }
    public static boolean playerGui(int id, EntityPlayer player) {
        return id == 0 && selected(player.func_70694_bm());
    }
    public static boolean ammunition(Item item) {
        return item instanceof HMGItemCustomMagazine || item instanceof HMGItemBullet_with_Internal_Bullet;
    }
    public static void hide() {
        List<Item> hidden = new ArrayList<Item>();
        for (Object value : Item.field_150901_e) {
            Item item = (Item)value;
            if (!ammunition(item)) continue;
            item.func_77637_a(null);
            hidden.add(item);
        }
        int removed = 0;
        Iterator recipes = CraftingManager.func_77594_a().func_77592_b().iterator();
        while (recipes.hasNext()) {
            ItemStack output = ((IRecipe)recipes.next()).func_77571_b();
            if (output != null && ammunition(output.func_77973_b())) {
                recipes.remove();
                removed++;
            }
        }
        if (FMLCommonHandler.instance().getSide().isClient() && Loader.isModLoaded("NotEnoughItems")) {
            try {
                Method hide = Class.forName("codechicken.nei.api.API").getMethod("hideItem", ItemStack.class);
                for (Item item : hidden) hide.invoke(null,new ItemStack(item,1,32767));
            } catch (ReflectiveOperationException err) {
                System.err.println("[DW Weapon Poses] NEI ammunition filter unavailable: " + err);
            }
        }
        System.out.println("[DW Weapon Poses] Hid " + hidden.size() + " ammunition items and " + removed + " recipes");
    }
}
