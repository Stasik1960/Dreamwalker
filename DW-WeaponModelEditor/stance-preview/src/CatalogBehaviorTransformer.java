package stance.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class CatalogBehaviorTransformer implements IClassTransformer {
    private static final String GUN = "handmadeguns.items.guns.HMGItem_Unified_Guns";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String COMMON = "stance/CatalogAmmo";
    private static final String DISPLAY = "stance/CatalogDisplay";

    public byte[] transform(String name, String mapped, byte[] bytes) {
        if (bytes == null || !(GUN.equals(mapped) || mapped.equals("handmadeguns.gui.HMGGuiHandler") || mapped.equals("handmadeguns.event.HMGLivingUpdateEvent")
                || mapped.equals("handmadeguns.event.HMGEventZoom") || mapped.equals("handmadeguns.event.AmmoHUDRenderer")
                || mapped.equals("handmadeguns.event.KillFeedHUD") || mapped.equals("handmadeguns.ClientProxyHMG")
                || mapped.equals("noppes.mpm.client.RenderEvent") || mapped.equals("handmadeguns.client.render.HMGRenderItemGun_U_NEW"))) return bytes;
        ClassNode c = new ClassNode();
        new ClassReader(bytes).accept(c,0);
        boolean changed = false;
        for (Object entry : c.methods) {
            MethodNode m = (MethodNode)entry;
            if (GUN.equals(mapped)) {
                if (m.name.equals("func_77663_a")) {
                    skip(m,COMMON,"playerItem","("+STACK+"Lnet/minecraft/entity/Entity;)Z",Opcodes.RETURN,1,3);
                } else if (m.name.equals("func_77624_a")) {
                    skip(m,COMMON,"selected","("+STACK+")Z",Opcodes.RETURN,1);
                } else continue;
            } else if (mapped.equals("noppes.mpm.client.RenderEvent") && m.name.equals("overlay") &&
                    m.desc.equals("(Lnet/minecraftforge/client/event/RenderGameOverlayEvent;)V")) {
                // This overlay consists only of the equipped item label and durability fraction.
                skip(m,DISPLAY,"holding","()Z",Opcodes.RETURN);
            } else if (mapped.endsWith("HMGLivingUpdateEvent") && m.name.equals("isHeadshot")
                    && m.desc.equals("(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;)Z")) {
                // The roleplay projectile has a fixed base damage. HMG's own
                // location multiplier applies only to its ordinary damage paths.
                skip(m,COMMON,"roleplayProjectile","(Lnet/minecraft/entity/Entity;)Z",Opcodes.IRETURN,2);
            } else if (mapped.endsWith("HMGGuiHandler")) {
                if (!m.name.equals("getClientGuiElement") && !m.name.equals("getServerGuiElement")) continue;
                skip(m,COMMON,"playerGui","(ILnet/minecraft/entity/player/EntityPlayer;)Z",Opcodes.ARETURN,-1,2);
            } else if (mapped.endsWith("HMGEventZoom") && m.name.equals("displayHUD")) {
                // Use HMG's normal empty-hand branch, including restoration of camera and reticle.
                for (AbstractInsnNode n : m.instructions.toArray())
                    if (n.getOpcode()==Opcodes.ASTORE && ((VarInsnNode)n).var==7)
                        m.instructions.insertBefore(n,new MethodInsnNode(Opcodes.INVOKESTATIC,DISPLAY,
                                "hudStack","("+STACK+")"+STACK,false));
            } else if (mapped.endsWith("HMGEventZoom") && m.name.equals("renderBullet")) {
                skip(m,COMMON,"selected","("+STACK+")Z",Opcodes.RETURN,4);
            } else if (mapped.endsWith("AmmoHUDRenderer") && m.name.equals("renderAmmoHUD")) {
                skip(m,COMMON,"selected","("+STACK+")Z",Opcodes.RETURN,3);
            } else if (mapped.endsWith("KillFeedHUD") && m.name.equals("addEntry")) {
                skip(m,COMMON,"selected","("+STACK+")Z",Opcodes.RETURN,2);
            } else if (mapped.endsWith("ClientProxyHMG") && m.desc.equals("()Z") &&
                    (m.name.equals("ReloadKey_isPressed") || m.name.equals("AttachmentKey_isPressed")
                    || m.name.equals("ChangeMagazineTypeClick") || m.name.equals("ModeKey_isPressed"))) {
                skip(m,DISPLAY,"holding","()Z",Opcodes.IRETURN);
            } else if (mapped.endsWith("HMGRenderItemGun_U_NEW") && m.name.equals("rendering_situation")) {
                for (AbstractInsnNode n : m.instructions.toArray()) {
                    if (!(n instanceof MethodInsnNode)) continue;
                    MethodInsnNode call=(MethodInsnNode)n;
                    if (!call.desc.equals("("+STACK+")I")) continue;
                    String hook = call.name.equals("remain_Bullet") ? "visualRounds" : call.name.equals("reloadTime") ? "visualReloadTime" : null;
                    if (hook == null) continue;
                    m.instructions.set(call,new MethodInsnNode(Opcodes.INVOKESTATIC,DISPLAY,hook,
                            "(Lhandmadeguns/items/guns/HMGItem_Unified_Guns;"+STACK+")I",false));
                }
            } else continue;
            changed = true;
        }
        if (!changed) return bytes;
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        c.accept(w);
        return w.toByteArray();
    }

    private static void skip(MethodNode m,String owner,String check,String desc,int ret,int... args) {
        InsnList code=new InsnList();
        for (int slot : args) code.add(new VarInsnNode(slot<0 ? Opcodes.ILOAD : Opcodes.ALOAD,Math.abs(slot)));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC,owner,check,desc,false));
        LabelNode original = new LabelNode();
        code.add(new JumpInsnNode(Opcodes.IFEQ,original));
        if (ret==Opcodes.ARETURN) code.add(new InsnNode(Opcodes.ACONST_NULL));
        if (ret==Opcodes.IRETURN) code.add(new InsnNode(Opcodes.ICONST_0));
        code.add(new InsnNode(ret));
        code.add(original);
        code.add(new FrameNode(Opcodes.F_SAME,0,null,0,null));
        m.instructions.insert(code);
    }
}
