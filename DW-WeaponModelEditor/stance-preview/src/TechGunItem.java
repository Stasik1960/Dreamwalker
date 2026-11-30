package stance;

import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

final class TechGunItem extends Item {
    final Catalog entry;

    private TechGunItem(Catalog entry) {
        this.entry = entry;
        func_77625_d(1);
        func_77655_b(entry.id);
        func_111206_d("minecraft:bow_standby");
    }

    static void register() {
        for (Catalog entry : Catalog.ITEMS.values()) {
            if (!entry.isTechGun()) continue;
            GameRegistry.registerItem(new TechGunItem(entry), entry.id);
        }
    }

    @Override public String func_77653_i(ItemStack stack) {
        return entry.title;
    }
}
