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
import net.minecraftforge.common.util.ForgeDirection;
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
    public static boolean tryPlace(EntityPlayer player, ItemStack stack, PlayerInteractEvent event) {
        if (stack == null || !player.func_70093_af() || event.action != PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK) return false;
        String id = Item.field_150901_e.func_148750_c(stack.func_77973_b());
        Block block = "HandmadeGuns:dw_wildwest_gatling".equals(id) ? gatling :
                      "HandmadeGuns:dw_wildwest_newspaper".equals(id) ? newspaper : null;
        if (block == null) return false;
        World world = player.field_70170_p;
        if (!world.field_72995_K && event.face == 1 && event.y < 255 &&
            world.func_147439_a(event.x, event.y, event.z).isSideSolid(world, event.x, event.y, event.z, ForgeDirection.UP) &&
            player.func_82247_a(event.x, event.y + 1, event.z, event.face, stack) &&
            world.func_147472_a(block, event.x, event.y + 1, event.z, false, 1, player, stack)) {
            int direction = ((int)Math.floor(player.field_70177_z * 4.0F / 360.0F + 0.5D)) & 3;
            if (world.func_147465_d(event.x, event.y + 1, event.z, block, direction, 3) && !player.field_71075_bZ.field_75098_d) {
                --stack.field_77994_a;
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
