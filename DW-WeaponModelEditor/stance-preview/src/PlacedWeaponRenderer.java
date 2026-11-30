package stance;

import cpw.mods.fml.client.registry.ClientRegistry;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;

/** Client-only rendering of the original full models. */
public final class PlacedWeaponRenderer extends TileEntitySpecialRenderer {
    private final IModelCustom gatling = AdvancedModelLoader.loadModel(new ResourceLocation("dwstancesample", "models/placed/gatling.obj"));
    private final IModelCustom newspaper = AdvancedModelLoader.loadModel(new ResourceLocation("dwstancesample", "models/placed/newspaper.obj"));
    private static final ResourceLocation GATLING_TEXTURE = new ResourceLocation("dwstancesample", "models/placed/gatling.png");
    private static final ResourceLocation NEWSPAPER_TEXTURE = new ResourceLocation("dwstancesample", "models/placed/newspaper.png");
    public static void installRenderers() { ClientRegistry.bindTileEntitySpecialRenderer(PlacedWeaponBlocks.PropTile.class, new PlacedWeaponRenderer()); }
    @Override public void func_147500_a(TileEntity tile, double x, double y, double z, float partial) {
        boolean paper = PlacedWeaponBlocks.isNewspaper(tile.func_145838_q());
        GL11.glPushMatrix();
        GL11.glTranslated(x + 0.5, y, z + 0.5);
        GL11.glRotatef(tile.func_145832_p() * 90F, 0, 1, 0);
        if (paper) {
            GL11.glTranslatef(-0.219F, 0.0985F, 0.086F);
            GL11.glRotatef(90F, 0, 0, 1);
        } else GL11.glTranslatef(0.053F, 0.511F, -0.197F);
        func_147499_a(paper ? NEWSPAPER_TEXTURE : GATLING_TEXTURE);
        GL11.glColor4f(1, 1, 1, 1);
        (paper ? newspaper : gatling).renderAll();
        GL11.glPopMatrix();
    }
}
