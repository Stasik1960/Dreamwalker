package stance.core;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
public final class ActionTransformer implements IClassTransformer {
 public byte[] transform(String name,String transformedName,byte[] data){
  if(data==null||!"net.minecraft.client.Minecraft".equals(transformedName))return data;
  ClassReader r=new ClassReader(data);ClassWriter w=new ClassWriter(r,ClassWriter.COMPUTE_MAXS);final int[] count={0};
  r.accept(new ClassVisitor(Opcodes.ASM5,w){public MethodVisitor visitMethod(int access,String n,String d,String s,String[] ex){
   MethodVisitor mv=super.visitMethod(access,n,d,s,ex);
   if(!((n.equals("func_147116_af")||n.equals("clickMouse")||n.equals("al"))&&d.equals("()V"))&&!((n.equals("func_147115_a")||n.equals("sendClickBlockToController")||n.equals("a"))&&d.equals("(Z)V")))return mv;
   final boolean click=d.equals("()V"); count[0]++;return new MethodVisitor(Opcodes.ASM5,mv){public void visitCode(){super.visitCode();Label proceed=new Label();super.visitMethodInsn(Opcodes.INVOKESTATIC,"stance/ActionClient",click?"click":"suppressClick","()Z",false);super.visitJumpInsn(Opcodes.IFEQ,proceed);super.visitInsn(Opcodes.RETURN);super.visitLabel(proceed);super.visitFrame(Opcodes.F_SAME,0,null,0,null);}};
  }},0);
  if(count[0]!=2)throw new IllegalStateException("DW action click hooks: "+count[0]);return w.toByteArray();
 }
}
