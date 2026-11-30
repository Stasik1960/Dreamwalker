package stance;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;
import org.lwjgl.opengl.GL11;

final class WesternHeld {
    private static final String PREFIX = "dw_wildwest_";
    private static final Map<String, FloatBuffer[]> NATIVE = RenderMatrices.load("/stance/western-native.tsv", 2);
    private static final Map<String, IModelCustom> MODELS = new HashMap<String, IModelCustom>();

    static boolean hasModel(String item) { return NATIVE.containsKey(item); }

    static float actionAge(ItemStack stack) {
        NBTTagCompound tag = stack.func_77978_p();
        Minecraft mc = Minecraft.func_71410_x();
        if (tag == null || mc.field_71441_e == null || tag.func_74767_n("DWActionReload")) return -1;
        int duration = tag.func_74762_e(Actions.DURATION);
        float age = mc.field_71441_e.func_82737_E() - tag.func_74763_f("DWActionStart") + TechGunRenderer.partialTick();
        return duration > 0 && age >= -1 && age < duration ? Math.max(0, age) : -1;
    }

    private static float smooth(float fraction) {
        float t = Math.max(0, Math.min(1, fraction));
        return t * t * (3 - 2 * t);
    }

    static float crossbowLowering(float age) {
        if (age < 2) return 0;
        if (age < 7) return smooth((age - 2) / 5);
        if (age < 14) return 1;
        return 1 - smooth((age - 14) / 6);
    }

    static float lowering(String item, ItemStack stack) {
        return item.startsWith(PREFIX + "crossbow_") ? crossbowLowering(actionAge(stack)) : 0;
    }

    static void draw(String item, ItemStack stack, boolean third) {
        String shortId = item.substring(PREFIX.length());
        String model = shortId;
        float age = actionAge(stack);
        if (shortId.startsWith("crossbow_")) {
            model = shortId.substring(0, shortId.length() - 2);
            if (age < 0 || age >= 14) model += "_loaded";
            else if (age >= 10) model += "_cocking";
            else model += "_empty";
        } else if (shortId.startsWith("bow_")) {
            model += age >= 3 && age < Actions.BOW_RELEASE_TICK ? "_draw" : "_idle";
            if (age >= 0) {
                float pull = smooth(age / 7) * (1 - smooth((age - Actions.BOW_RELEASE_TICK + 1) / 2));
                GL11.glTranslatef(0, .13f * pull, .15f * pull);
                GL11.glRotatef(7 * pull, 0, 0, 1);
            }
        }
        RenderMatrices.apply(NATIVE.get(item)[third ? 1 : 0]);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glColor4f(1, 1, 1, 1);
            Minecraft.func_71410_x().func_110434_K().func_110577_a(asset(model, ".png"));
            IModelCustom mesh = MODELS.get(model);
            if (mesh == null) {
                mesh = AdvancedModelLoader.loadModel(asset(model, ".obj"));
                MODELS.put(model, mesh);
            }
            mesh.renderAll();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static ResourceLocation asset(String model, String suffix) {
        return new ResourceLocation("dwstancesample", "models/held/" + model + suffix);
    }
}
