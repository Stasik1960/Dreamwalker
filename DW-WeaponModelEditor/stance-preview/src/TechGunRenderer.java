package stance;

import cpw.mods.fml.common.FMLCommonHandler;
import java.nio.FloatBuffer;
import java.util.Map;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import org.lwjgl.opengl.GL11;
import techguns.client.renderer.item.DWTechModel;

public final class TechGunRenderer implements IItemRenderer {
    private static final Map<String, FloatBuffer[]> POSES = RenderMatrices.load("/stance/tech-poses.tsv", 4);
    private static float partialTick;

    static float partialTick() { return partialTick; }
    private final Catalog item;
    private final ResourceLocation texture;
    private DWTechModel model;

    private TechGunRenderer(Catalog item) {
        this.item = item;
        texture = new ResourceLocation("dwstancesample", "techguns/" + item.id + "/texture.png");
    }

    static void install() {
        for (Catalog entry : Catalog.ITEMS.values()) {
            if (!entry.isTechGun()) continue;
            Item item = GameRegistry.findItem(entry.mod, entry.id);
            if (item == null) throw new IllegalStateException("Unregistered weapon " + entry.key());
            MinecraftForgeClient.registerItemRenderer(item, new TechGunRenderer(entry));
        }
        FMLCommonHandler.instance().bus().register(new Frames());
    }

    public static final class Frames {
        @SubscribeEvent public void frame(TickEvent.RenderTickEvent event) {
            if (event.phase == TickEvent.Phase.START) partialTick = event.renderTickTime;
        }
    }

    @Override public boolean handleRenderType(ItemStack stack, ItemRenderType type) {
        return type == ItemRenderType.EQUIPPED_FIRST_PERSON || type == ItemRenderType.EQUIPPED || type == ItemRenderType.ENTITY || type == ItemRenderType.INVENTORY;
    }

    @Override public boolean shouldUseRenderHelper(ItemRenderType type, ItemStack stack, ItemRendererHelper helper) {
        return true;
    }

    @Override public void renderItem(ItemRenderType type, ItemStack stack, Object... args) {
        Minecraft client = Minecraft.func_71410_x();
        if (model == null) {
            try {
                model = new DWTechModel(item.model, item.renderer, item.rendererArguments, texture, item.visualCapacity);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot load TechGuns model for " + item.id,e);
            }
        }
        int action = 0;
        byte attack = 0;
        float progress = 0;
        NBTTagCompound tag = stack.func_77978_p();
        if (tag != null && client.field_71441_e != null && type != ItemRenderType.ENTITY) {
            long start = tag.func_74763_f("DWActionStart");
            int duration = tag.func_74762_e(Actions.DURATION);
            float elapsed = client.field_71441_e.func_82737_E() - start + partialTick;
            if (duration > 0 && elapsed >= -2 && elapsed < duration) {
                action = tag.func_74767_n("DWActionReload") ? 2 : 1;
                attack = tag.func_74771_c("DWActionVariant");
                progress = Math.max(0,elapsed / duration);
            }
        }
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT | GL11.GL_TEXTURE_BIT);
        try {
            if (type == ItemRenderType.EQUIPPED && args.length > 1
                    && args[1] instanceof EntityLivingBase && Loader.isModLoaded("customplayermodels")) {
                float shift = HandBounds.outerFaceShift((EntityLivingBase)args[1]);
                GL11.glTranslatef(-.11785113f*shift, 0, .11785113f*shift);
            }
            FloatBuffer[] poses = POSES.get(item.id);
            boolean raised = Sample.raised(stack);
            if (poses != null && (type == ItemRenderType.EQUIPPED_FIRST_PERSON || type == ItemRenderType.EQUIPPED)) {
                int index = (type == ItemRenderType.EQUIPPED ? 2 : 0) + (raised ? 1 : 0);
                RenderMatrices.apply(poses[index]);
            }
            client.func_110434_K().func_110577_a(texture);
            draw(type, Sample.raised(stack), action, progress, attack);
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private void draw(ItemRenderType type, boolean raised, int action, float progress, byte attack) {
        model.draw(type, raised, action, progress, attack);
    }
}
