package techguns.client.renderer.item;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IItemRenderer.ItemRenderType;
import org.lwjgl.opengl.GL11;
import techguns.client.models.ModelModel;
import techguns.client.models.ModelFragGrenade;
import techguns.client.models.ModelAkimbo;
import techguns.client.models.ModelMultipart;

/** Invokes the original model and action transforms with the DreamWalker item state. */
public final class DWTechModel {
    private final RenderGunBase gun;
    private final RenderGrenade grenade;
    private final ModelMultipart model;
    private final int rounds;
    private final boolean dual;

    public DWTechModel(String modelName, String rendererName, String constructor, ResourceLocation texture, int rounds)
            throws ReflectiveOperationException {
        String[] models = modelName.split(":");
        Class<?> modelType = Class.forName("dw.tgassets.client.models." + models[0]);
        ModelMultipart simple = models.length > 1 ? null : loadModel(modelType);
        Class<?> rendererType = Class.forName("dw.tgassets.client.renderer.item." + rendererName);
        Object original = renderer(rendererType, constructor, simple, texture);
        gun = original instanceof RenderGunBase ? (RenderGunBase) original : null;
        grenade = original instanceof RenderGrenade ? (RenderGrenade) original : null;
        if (gun == null && grenade == null) throw new IllegalArgumentException(rendererName);
        this.rounds = rounds;
        dual = gun instanceof RenderGunAkimbo;
        if (dual) {
            Class<?> single = Class.forName("dw.tgassets.client.models." + models[1]);
            model = new ModelAkimbo((ModelMultipart) single.getConstructor().newInstance(),
                    ((RenderGunAkimbo)gun).partsPerGun);
            gun.model = model;
        } else {
            model = simple;
        }
    }

    private static ModelMultipart loadModel(Class<?> type) throws ReflectiveOperationException {
        if (type == ModelModel.class) return new ModelModel("models/guns/grenadelauncher.obj");
        if (type == ModelFragGrenade.class) return new ModelFragGrenade(true);
        return (ModelMultipart)type.getConstructor().newInstance();
    }

    private static Object renderer(Class<?> type,String constructor,ModelMultipart model,ResourceLocation texture)
            throws ReflectiveOperationException {
        String[] constants = constructor.split(":");
        String signature = constants[0];
        Class<?>[] types = new Class<?>[signature.length()+2];
        Object[] args = new Object[types.length];
        types[0]=ModelMultipart.class;
        types[1]=ResourceLocation.class;
        args[0]=model;
        args[1]=texture;
        for (int i=0; i<signature.length(); i++) {
            String value = constants[i+1];
            switch (signature.charAt(i)) {
                case 'F': types[i+2]=float.class; args[i+2]=Float.valueOf(value); break;
                case 'Z': types[i+2]=boolean.class; args[i+2]=!"0".equals(value); break;
                case 'I': types[i+2]=int.class; args[i+2]=Integer.valueOf(value); break;
                default: throw new IllegalArgumentException(signature);
            }
        }
        return type.getConstructor(types).newInstance(args);
    }

    public void draw(ItemRenderType view, boolean raised, int action, float progress, byte attack) {
        if (grenade != null) {
            drawGrenade(view, raised, action == 1 ? progress : 0);
            return;
        }
        for (int part = 0; part < gun.parts; part++) {
            GL11.glPushMatrix();
            try {
                if (view == ItemRenderType.EQUIPPED_FIRST_PERSON) {
                    if (!raised) lowerInFirstPerson(dual);
                    gun.GL_Transform_FirstPerson(part, action == 1 ? progress : 0, attack);
                    if (action == 2) gun.GL_Transform_reloading(part, progress, attack);
                    else if (action == 1) gun.GL_Transform_firing(part, progress, attack);
                    else gun.GL_Transform_Translate(part);
                } else if (view == ItemRenderType.EQUIPPED) {
                    gun.transformEquippedAimedRotation(part);
                    if (!raised) GL11.glRotatef(20f, 1, 0, 0);
                    gun.GL_Transform_Equipped(part, action == 1 ? progress : 0, attack);
                    if (action == 2) gun.GL_TransformReload_Equipped(part, progress, attack);
                    else if (action == 1) gun.GL_TransformRecoil_Equipped(part, progress, attack);
                } else if (view == ItemRenderType.INVENTORY) {
                    gun.GL_Transform_Icon(part);
                } else {
                    gun.GL_Transform_Ground(part);
                }
                if (gun.handleDamageValue) {
                    model.render(null, 0, 0, 0, 0, 0, .0625f, rounds,
                            action == 2 ? progress : 10f, view, part, action == 1 ? progress : 0);
                } else {
                    model.func_78088_a(null, 0, 0, 0, 0, 0, .0625f);
                }
            } finally {
                GL11.glPopMatrix();
            }
        }
    }

    private void drawGrenade(ItemRenderType view, boolean raised, float progress) {
        if (view == ItemRenderType.EQUIPPED_FIRST_PERSON) {
            if (!raised) lowerInFirstPerson(false);
            grenade.GL_Transform_FirstPerson(progress);
        } else if (view == ItemRenderType.EQUIPPED) {
            grenade.GL_Transform_Equipped();
        } else if (view == ItemRenderType.INVENTORY) {
            grenade.GL_Transform_Icon();
        } else {
            grenade.GL_Transform_Ground();
        }
        model.render(null, 0, 0, 0, 0, 0, .0625f, 0, 0, view, 0, progress);
    }

    private static void lowerInFirstPerson(boolean dual) {
        // Forge's first-person item mount is turned 45 degrees from the eye.
        // Lean around the camera's horizontal axis, then bring the barrel across the chest.
        GL11.glTranslatef(.08f, -.10f, .02f);
        GL11.glRotatef(dual ? -18f : -14f, .70710677f, 0, .70710677f);
        if (!dual) GL11.glRotatef(62f, 0, 1, 0);
    }
}
