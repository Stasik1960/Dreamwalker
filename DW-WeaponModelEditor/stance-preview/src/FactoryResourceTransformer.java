package stance.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

public final class FactoryResourceTransformer implements IClassTransformer {
    public byte[] transform(String name, String mapped, byte[] bytes) {
        if (bytes == null || !"handmadeguns.HMGGunMaker".equals(mapped)) return bytes;
        ClassNode cls = new ClassNode();
        new ClassReader(bytes).accept(cls,0);
        for (Object value : cls.methods) {
            MethodNode method = (MethodNode)value;
            if (!"load".equals(method.name) || !"(ZLjava/io/File;)V".equals(method.desc)) continue;
            for (AbstractInsnNode node : method.instructions.toArray()) {
                if (!(node instanceof MethodInsnNode)) continue;
                MethodInsnNode call=(MethodInsnNode)node;
                if (!call.owner.equals(cls.name) || !call.desc.startsWith("(Ljava/lang/String;)") ||
                    !(call.name.equals("getCachedModel") || call.name.equals("getCachedResourceLocation"))) continue;
                InsnList code = new InsnList();
                code.add(new VarInsnNode(Opcodes.ALOAD,8)); // HMG's parsed registry ID.
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"stance/FactoryResources","forGun",
                        "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;"));
                method.instructions.insertBefore(call,code);
            }
            ClassWriter out=new ClassWriter(ClassWriter.COMPUTE_MAXS);
            cls.accept(out);
            return out.toByteArray();
        }
        return bytes;
    }
}
