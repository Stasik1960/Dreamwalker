package stance;

import cpw.mods.fml.common.registry.GameRegistry;
import handmadeguns.client.render.GunState;
import handmadeguns.client.render.HMGGunParts;
import handmadeguns.client.render.HMGRenderItemGun_U_NEW;
import net.minecraft.item.Item;

public final class RevolverParts {
    private static Item enfield;
    static void prepare(String item, net.minecraftforge.client.IItemRenderer renderer) {
        if (!"Enfield Mk 2 Revolver".equals(item) || !(renderer instanceof HMGRenderItemGun_U_NEW)) return;
        for (HMGGunParts root : ((HMGRenderItemGun_U_NEW)renderer).partsRender_gun.partslist) seatHammer(root);
    }
    private static void seatHammer(HMGGunParts part) {
        // HMG's fallback mat32 reload moves the hammer +0.5 in local Y.
        // This OBJ already places it at the hinge on the stationary frame.
        if ("mat32".equals(part.partsname)) part.AddRenderinfReload(0,0,0,0,0,0);
        if (part.childs != null) for (HMGGunParts child : part.childs) seatHammer(child);
    }

    public static boolean hide(Object partObject, Object state) {
        HMGGunParts part = (HMGGunParts)partObject;
        if (part == null) return false;
        if (!"mat3".equals(part.partsname) && !"mat24".equals(part.partsname)) return false;
        if (enfield == null) enfield = GameRegistry.findItem("HandmadeGuns","Enfield Mk 2 Revolver");
        if (enfield == null || HMGRenderItemGun_U_NEW.gunitem != enfield) return false;
        return (state == GunState.Reload) ? "mat3".equals(part.partsname) : "mat24".equals(part.partsname);
    }
}
