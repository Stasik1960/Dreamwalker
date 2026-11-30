package stance.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

public final class UnifiedCameraTransformer implements IClassTransformer {
    private static final String RENDERER = "handmadeguns.client.render.HMGRenderItemGun_U_NEW";
    private static final String HOOK = "stance/UnifiedCamera";

    public byte[] transform(String name,String mapped,byte[] bytes) {
        if (bytes == null || !RENDERER.equals(mapped)) return bytes;
        ClassNode cls = new ClassNode();
        new ClassReader(bytes).accept(cls,0);
        for (Object method : cls.methods) {
            MethodNode render = (MethodNode)method;
            if (!render.name.equals("rendering") || !render.desc.startsWith("(Lnet/minecraftforge/client/IItemRenderer$ItemRenderType;Lnet/minecraft/item/ItemStack;")) continue;
            MethodInsnNode priorScale = null;
            for (AbstractInsnNode node : render.instructions.toArray()) {
                if (!(node instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode)node;
                if (scale(call)) priorScale = call;
                if (!call.owner.equals("handmadeguns/event/HMGEventZoom") || !call.name.equals("setUp3DView")) continue;

                // HMG 3.2.8 scales by its FOV factor, replaces both matrices,
                // then scales by 0.1 for its own near plane. These operations
                // belong together for both the opaque and translucent pass.
                AbstractInsnNode after = call.getNext();
                for (int i=0;i<3;i++) {
                    while (after != null && after.getOpcode()<0) after=after.getNext();
                    if (!(after instanceof LdcInsnNode) || !Float.valueOf(.1f).equals(((LdcInsnNode)after).cst)) return bytes;
                    after=after.getNext();
                }
                while (after != null && after.getOpcode()<0) after=after.getNext();
                if (priorScale == null || !(after instanceof MethodInsnNode) || !scale((MethodInsnNode)after)) return bytes;
                hook(render,priorScale,"scale");
                hook(render,call,"setup");
                hook(render,(MethodInsnNode)after,"scale");
                ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                cls.accept(out);
                return out.toByteArray();
            }
        }
        return bytes;
    }

    private static boolean scale(MethodInsnNode call) {
        return call.owner.equals("org/lwjgl/opengl/GL11") && call.name.equals("glScalef") && call.desc.equals("(FFF)V");
    }

    private static void hook(MethodNode method, MethodInsnNode call, String name) {
        method.instructions.insertBefore(call,new VarInsnNode(Opcodes.ALOAD,2));
        call.owner=HOOK;
        call.name=name;
        call.desc=call.desc.replace(")V","Lnet/minecraft/item/ItemStack;)V");
    }
}
