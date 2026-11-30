package stance.core;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
public class CompatTransformer implements IClassTransformer {
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null) return null;
        if ("noppes.mpm.client.RenderEvent".equals(transformedName)) return transformMpm(bytes);
        if (!"net.minecraft.client.renderer.entity.RenderManager".equals(transformedName)) return bytes;
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final int[] matches = new int[2];
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, exceptions);
                if (!(name.equals("func_147939_a") || name.equals("a")) || !(desc.equals("(Lnet/minecraft/entity/Entity;DDDFFZ)Z") || desc.equals("(Lsa;DDDFFZ)Z"))) return mv;
                matches[0]++;
                final boolean raw = desc.startsWith("(Lsa;");
                final String entity = raw ? "sa" : "net/minecraft/entity/Entity";
                final String render = raw ? "bno" : "net/minecraft/client/renderer/entity/Render";
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) {
                        if (opcode == Opcodes.INVOKEVIRTUAL && owner.equals(render) && (name.equals("func_76986_a") || name.equals("a")) && desc.equals("(L"+entity+";DDDFF)V")) {
                            matches[1]++;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "stance/Compat", "draw", "(L"+render+";L"+entity+";DDDFF)V", false);
                        } else super.visitMethodInsn(opcode, owner, name, desc, itf);
                    }
                };
            }
        }, 0);
        // DW-Vanish sorts earlier and may already own the same dispatch.
        if (matches[1] == 0) return bytes;
        System.out.println("[StanceDemo] CPM/MPM dispatch installed");
        return writer.toByteArray();
    }
    private byte[] transformMpm(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        final int[] matches = {0};
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, sig, exceptions);
                if (!(name.equals("pre") && desc.equals("(Lnet/minecraftforge/client/event/RenderPlayerEvent$Pre;)V")) &&
                    !(name.equals("special") && desc.equals("(Lnet/minecraftforge/client/event/RenderPlayerEvent$Specials$Pre;)V")) &&
                    !(name.equals("post") && desc.equals("(Lnet/minecraftforge/client/event/RenderLivingEvent$Post;)V"))) return mv;
                matches[0]++;
                return new MethodVisitor(Opcodes.ASM5, mv) {
                    public void visitCode() {
                        super.visitCode(); Label proceed = new Label();
                        super.visitVarInsn(Opcodes.ALOAD, 1);
                        super.visitMethodInsn(Opcodes.INVOKESTATIC, "stance/Compat", "bypass", "(Lcpw/mods/fml/common/eventhandler/Event;)Z", false);
                        super.visitJumpInsn(Opcodes.IFEQ, proceed); super.visitInsn(Opcodes.RETURN);
                        super.visitLabel(proceed); super.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
                    }
                };
            }
        }, 0);
        if (matches[0] != 3) throw new IllegalStateException("DW Vanish MPM hook mismatch: " + matches[0]);
        return writer.toByteArray();
    }}
