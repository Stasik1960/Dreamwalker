package stance.core;
import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.util.Map;
@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.SortingIndex(1100)
@IFMLLoadingPlugin.TransformerExclusions({"stance.core."})
public class Plugin implements IFMLLoadingPlugin {
 public String[] getASMTransformerClass(){return new String[]{"stance.core.Plugin$Transform","stance.core.CompatTransformer","stance.core.UnifiedCameraTransformer","stance.core.FactoryResourceTransformer","stance.core.CatalogBehaviorTransformer","stance.core.RevolverTransformer","stance.core.ActionTransformer","stance.core.BundleTransformer"};}
 public String getModContainerClass(){return null;} public String getSetupClass(){return null;} public void injectData(Map<String,Object>d){}public String getAccessTransformerClass(){return null;}
 public static class Transform implements IClassTransformer {
  public byte[] transform(String n,String name,byte[] data){
   if(data==null||!(name.equals("net.minecraft.client.model.ModelBiped")||name.startsWith("noppes.mpm.client.model.")))return data;
   ClassNode c=new ClassNode();new ClassReader(data).accept(c,0);boolean changed=false;
   for(Object obj:c.methods){MethodNode m=(MethodNode)obj;
    if(!(m.name.equals("func_78087_a")||m.name.equals("setRotationAngles")||m.name.equals("a"))||!m.desc.startsWith("(FFFFFFL")||!m.desc.endsWith(";)V"))continue;
    for(AbstractInsnNode ins:m.instructions.toArray())if(ins.getOpcode()==Opcodes.RETURN){
     InsnList add=new InsnList();add.add(new VarInsnNode(Opcodes.ALOAD,0));add.add(new VarInsnNode(Opcodes.ALOAD,7));
     add.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"stance/ArmPose","apply","(Ljava/lang/Object;Ljava/lang/Object;)V",false));m.instructions.insertBefore(ins,add);changed=true;
    }
   }
   if(!changed)return data;
   System.out.println("[StanceDemo] Pose hook "+name);ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);return w.toByteArray();
  }
 }
}
