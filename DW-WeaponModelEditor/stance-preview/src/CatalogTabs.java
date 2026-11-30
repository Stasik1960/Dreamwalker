package stance;

import cpw.mods.fml.common.registry.GameRegistry;
import cpw.mods.fml.relauncher.ReflectionHelper;
import handmadeguns.HandmadeGunsCore;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

final class CatalogTabs {
    private static final class Tab extends CreativeTabs {
        private Item icon;
        Tab(String label) {
            super(label);
        }
        @Override public Item func_78016_d() {
            return icon == null ? Items.field_151031_f : icon;
        }
        void assign(Item item) {
            item.func_77637_a(this);
            if (icon == null) icon = item;
        }
    }

    static void assign() {
        CreativeTabs western = HandmadeGunsCore.tabshmg.get("DW_WildWest_Models");
        if (western == null) western = new Tab("dwWildWest");
        boolean hasTechGuns = false;
        for (Catalog entry : Catalog.ITEMS.values()) hasTechGuns |= entry.isTechGun();
        Tab techGuns = hasTechGuns ? new Tab("dwTechGuns") : null;
        for (Catalog entry : Catalog.ITEMS.values()) {
            Item item = GameRegistry.findItem(entry.mod, entry.id);
            if (item == null) continue;
            if (entry.isTechGun()) techGuns.assign(item);
            else if (entry.id.startsWith("dw_wildwest_")) {
                if (western instanceof Tab) ((Tab)western).assign(item);
                else item.func_77637_a(western);
            }
            else item.func_77637_a(HandmadeGunsCore.tabhmg);
        }
    }
    static void supplyLegacyIcons() {
        // The filtered bundle can omit the item a legacy tab names as its icon.
        for (CreativeTabs tab : CreativeTabs.field_78032_a) {
            if (tab == null) continue;
            String label = tab.func_78013_b();
            if (!"HMG_GVCGuns".equals(label) && !"VehicleWeapons".equals(label)) continue;
            ItemStack icon = tab.func_151244_d();
            if (icon != null && icon.func_77973_b() != null) continue;
            ReflectionHelper.setPrivateValue(CreativeTabs.class, tab, new ItemStack(Items.field_151031_f),
                    "field_151245_t", "theIconItemStack");
        }
    }

}
