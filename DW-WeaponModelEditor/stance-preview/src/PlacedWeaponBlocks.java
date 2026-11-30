package stance;

import cpw.mods.fml.common.registry.GameRegistry;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Server-side placement and ordinary block drops for the decorative props. */
public final class PlacedWeaponBlocks {
    private static Block gatling, newspaper;
    private PlacedWeaponBlocks() {}
    public static void register() {
        gatling = new PropBlock("dw_wildwest_gatling", false);
        newspaper = new PropBlock("dw_wildwest_newspaper", true);
        GameRegistry.registerBlock(gatling, "placed_gatling");
        GameRegistry.registerBlock(newspaper, "placed_newspaper");
        GameRegistry.registerTileEntity(PropTile.class, "dw_placed_weapon");
    }
    private static Block propFor(ItemStack stack) {
        if (stack == null) return null;
        String id = Item.field_150901_e.func_148750_c(stack.func_77973_b());
        return "HandmadeGuns:dw_wildwest_gatling".equals(id) ? gatling :
               "HandmadeGuns:dw_wildwest_newspaper".equals(id) ? newspaper : null;
    }

    static boolean isPropItem(ItemStack stack) { return propFor(stack) != null; }

    public static boolean tryPlace(EntityPlayer player, ItemStack stack, PlayerInteractEvent event) {
        if (!player.func_70093_af() || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return false;
        Block block = propFor(stack);
        if (block == null) return false;

        World world = player.field_70170_p;
        int x = event.x, y = event.y + 1, z = event.z;
        if (!world.field_72995_K && event.face == 1 && y < 256 &&
            world.func_147439_a(x, y - 1, z).isSideSolid(world, x, y - 1, z, ForgeDirection.UP) &&
            player.func_82247_a(x, y, z, event.face, stack) &&
            world.func_147472_a(block, x, y, z, false, 1, player, stack)) {
            int direction = ((int)Math.floor(player.field_70177_z * 4.0F / 360.0F + 0.5D)) & 3;
            BlockSnapshot before = BlockSnapshot.getBlockSnapshot(world, x, y, z);
            if (world.func_147465_d(x, y, z, block, direction, 3)) {
                if (ForgeEventFactory.onPlayerBlockPlace(player, before, ForgeDirection.UP).isCanceled()) {
                    before.restore(true, false);
                } else if (!player.field_71075_bZ.field_75098_d) {
                    if (--stack.field_77994_a == 0) player.field_71071_by.func_70299_a(player.field_71071_by.field_70461_c, null);
                    player.field_71069_bz.func_75142_b();
                }
            }
        }
        return true;
    }
    public static boolean isProp(Block block) { return block == gatling || block == newspaper; }
    public static final class PropTile extends TileEntity {
        @Override public AxisAlignedBB getRenderBoundingBox() {
            return AxisAlignedBB.func_72330_a(field_145851_c - 1, field_145848_d, field_145849_e - 1, field_145851_c + 2, field_145848_d + 2, field_145849_e + 2);
        }
    }
    private static final class PropBlock extends Block {
        private final String itemName;
        PropBlock(String itemName, boolean flat) {
            super(Material.field_151575_d);
            this.itemName = itemName;
            func_149711_c(0.5F);
            if (flat) func_149676_a(0.18F, 0.0F, 0.18F, 0.82F, 0.18F, 0.82F);
        }
        @Override public boolean func_149662_c() { return false; }
        @Override public boolean func_149686_d() { return false; }
        @Override public int func_149645_b() { return -1; }
        @Override public boolean hasTileEntity(int metadata) { return true; }
        @Override public TileEntity createTileEntity(World world, int metadata) { return new PropTile(); }
        @Override public Item func_149650_a(int meta, Random random, int fortune) { return GameRegistry.findItem("HandmadeGuns", itemName); }
    }
    static boolean isNewspaper(Block block) { return block == newspaper; }
}
