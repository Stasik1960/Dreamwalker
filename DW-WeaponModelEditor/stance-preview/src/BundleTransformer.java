package stance.core;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Redirect HMG's four pack-root File constructions to the embedded cache. */
public final class BundleTransformer implements IClassTransformer {
    public byte[] transform(String name, String mappedName, byte[] bytes) {
        if (bytes == null || !("handmadeguns.HandmadeGunsCore".equals(mappedName)
                || "handmadeguns.command.HMG_CommandReloadparm".equals(mappedName)
                || "handmadeguns.Handler.MessageCatch_Reloadparm".equals(mappedName))) return bytes;
        ClassNode cls = new ClassNode();
        new ClassReader(bytes).accept(cls, 0);
        int changes = 0;
        for (Object value : cls.methods) {
            MethodNode method = (MethodNode) value;
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof LdcInsnNode) || !"handmadeguns_Packs".equals(((LdcInsnNode) instruction).cst)) continue;
                AbstractInsnNode next = instruction.getNext();
                while (next != null && next.getOpcode() < 0) next = next.getNext();
                if (!(next instanceof MethodInsnNode)) throw new IllegalStateException("Unexpected HMG pack path bytecode");
                MethodInsnNode constructor = (MethodInsnNode) next;
                if (!"java/io/File".equals(constructor.owner) || !"<init>".equals(constructor.name)
                        || !"(Ljava/io/File;Ljava/lang/String;)V".equals(constructor.desc))
                    throw new IllegalStateException("Unexpected HMG pack File constructor");
                InsnList replacement = new InsnList();
                replacement.add(new InsnNode(Opcodes.DUP));
                replacement.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "stance/Bundle", "path",
                        "(Ljava/io/File;)Ljava/lang/String;", false));
                method.instructions.insertBefore(instruction, replacement);
                method.instructions.remove(instruction);
                changes++;
            }
        }
        int expected = "handmadeguns.HandmadeGunsCore".equals(mappedName) ? 2 : 1;
        if (changes != expected) throw new IllegalStateException("Unexpected HMG pack path count: " + changes);
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cls.accept(out);
        return out.toByteArray();
    }
}
