package stance.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Filter the Enfield's mutually exclusive baked model groups. */
public final class RevolverTransformer implements IClassTransformer {
    public byte[] transform(String name, String mappedName, byte[] bytes) {
        if (bytes == null || !"handmadeguns.client.render.PartsRender_Gun".equals(mappedName)) return bytes;
        ClassNode cls = new ClassNode();
        new ClassReader(bytes).accept(cls, 0);
        for (Object value : cls.methods) {
            MethodNode method = (MethodNode) value;
            if (!"partModel_render".equals(method.name) || !method.desc.startsWith(
                    "(Lhandmadeguns/client/render/HMGGunParts;Lhandmadeguns/client/render/GunState;")) continue;
            LabelNode proceed = new LabelNode();
            InsnList hook = new InsnList();
            hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
            hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
            hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "stance/RevolverParts", "hide",
                    "(Ljava/lang/Object;Ljava/lang/Object;)Z", false));
            hook.add(new JumpInsnNode(Opcodes.IFEQ, proceed));
            hook.add(new InsnNode(Opcodes.ICONST_1));
            hook.add(new InsnNode(Opcodes.IRETURN));
            hook.add(proceed);
            hook.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(hook);
            ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
            cls.accept(out);
            return out.toByteArray();
        }
        System.err.println("[DW Weapon Poses] Enfield part hook not found");
        return bytes;
    }
}
