package stance;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

@Mod(modid="dwstancesample",name="dreamwalker-weapon",version="1.1.0",dependencies="required-after:HandmadeGuns",acceptableRemoteVersions="*")
public class Sample {
    @Mod.Instance("dwstancesample") public static Sample instance;
    private static final String TAG = "DWPreviewRaised";

    static Catalog entry(ItemStack stack) {
        if (stack == null) return null;
        return Catalog.ITEMS.get(Item.field_150901_e.func_148750_c(stack.func_77973_b()));
    }
    static boolean twoHanded(ItemStack stack) { Catalog e = entry(stack); return e != null && e.twoHanded; }
    static boolean selected(ItemStack stack) { return entry(stack) != null; }
    static boolean raised(ItemStack stack) {
        return stack != null && stack.func_77978_p() != null && stack.func_77978_p().func_74767_n(TAG);
    }

    @Mod.EventHandler public void preInit(cpw.mods.fml.common.event.FMLPreInitializationEvent event) { TechGunItem.register(); PlacedWeaponBlocks.register(); }
    @Mod.EventHandler public void init(FMLInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        Actions.install();
        if (event.getSide() == Side.CLIENT) { ClientPose.install(); ActionClient.install(); TechGunRenderer.install(); PlacedWeaponRenderer.installRenderers(); }
    }
    @Mod.EventHandler public void postInit(cpw.mods.fml.common.event.FMLPostInitializationEvent event) {
        CatalogTabs.assign();
        Item shovel = cpw.mods.fml.common.registry.GameRegistry.findItem("HandmadeGuns", "M1943 Shovel");
        if (shovel != null) shovel.func_77656_e(0);
        CatalogAmmo.hide();
        if (event.getSide() == Side.CLIENT) CatalogTabs.supplyLegacyIcons();
    }
    @SubscribeEvent public void mining(net.minecraftforge.event.world.BlockEvent.BreakEvent event) {
        if (event.getPlayer() != null && selected(event.getPlayer().func_70694_bm())) {
            ItemStack stack=event.getPlayer().func_70694_bm(); Catalog e=entry(stack);
            if (!raised(stack) || !e.id.equals("M1943 Shovel")) event.setCanceled(true);
        }
    }
    @SubscribeEvent public void melee(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        ItemStack stack=event.entityPlayer.func_70694_bm();
        if (!selected(stack)) return;
        event.setCanceled(true);
        if (!event.entityPlayer.field_70170_p.field_72995_K && raised(stack) && Actions.melee(entry(stack)))
            event.target.func_70097_a(net.minecraft.util.DamageSource.func_76365_a(event.entityPlayer),2.0F);
    }
    @SubscribeEvent public void breakSpeed(net.minecraftforge.event.entity.player.PlayerEvent.BreakSpeed event) {
        ItemStack stack=event.entityPlayer.func_70694_bm();
        if (selected(stack) && raised(stack) && entry(stack).id.equals("M1943 Shovel"))
            event.newSpeed = new ItemStack(net.minecraft.init.Items.field_151051_r).func_150997_a(event.block);
    }
    @SubscribeEvent public void harvest(net.minecraftforge.event.entity.player.PlayerEvent.HarvestCheck event) {
        ItemStack stack=event.entityPlayer.func_70694_bm();
        if (selected(stack) && raised(stack) && entry(stack).id.equals("M1943 Shovel"))
            event.success = event.success || new ItemStack(net.minecraft.init.Items.field_151051_r).func_150998_b(event.block);
    }
    @SubscribeEvent public void use(PlayerInteractEvent event) {
        // A canceled client-side block interaction never sends the placement packet.
        if (event.action == PlayerInteractEvent.Action.LEFT_CLICK_BLOCK || event.entityPlayer.field_70170_p.field_72995_K) return;
        ItemStack stack = event.entityPlayer.func_70694_bm();
        if (PlacedWeaponBlocks.tryPlace(event.entityPlayer, stack, event)) { event.setCanceled(true); return; }
        // Vanilla may send an air-use packet after the same block-use click.
        if (event.entityPlayer.func_70093_af() && PlacedWeaponBlocks.isPropItem(stack)) {
            event.setCanceled(true);
            return;
        }
        if (!selected(stack)) return;
        if (stack.func_77978_p() == null) {
            Item item = stack.func_77973_b();
            if (item instanceof HMGItem_Unified_Guns)
                ((HMGItem_Unified_Guns)item).checkTags(stack);
            else
                stack.func_77982_d(new NBTTagCompound());
        }
        stack.func_77978_p().func_74757_a(TAG,!raised(stack));
        event.entityPlayer.field_71069_bz.func_75142_b();
        event.setCanceled(true);
    }
}
