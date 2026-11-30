package stance;
import net.minecraft.client.model.*;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
public final class ArmPose {
 public static void apply(Object model,Object entity){
  if(!(model instanceof ModelBiped)||!(entity instanceof EntityPlayer))return;
  ItemStack s=((EntityPlayer)entity).func_70694_bm();
  if(!Sample.selected(s)||!Sample.raised(s))return;
  ModelBiped m=(ModelBiped)model;
  if(m.field_78112_f==null||m.field_78116_c==null)return;
  float pitch=m.field_78116_c.field_78795_f-(float)Math.PI/2;
  float yaw=m.field_78116_c.field_78796_g;
  Catalog entry=Sample.entry(s);
  // Leave the vanilla biped attack pose intact during melee swings.
  if(Actions.melee(entry) && m.field_78095_p>0) return;
  boolean reading="dw_wildwest_newspaper".equals(entry.id);
  if(reading){
   pitch-=(float)Math.toRadians(14);
   yaw-=(float)Math.toRadians(22);
  }
  float lower=WesternHeld.lowering(entry.id,s);
  blend(m.field_78112_f,pitch,yaw,lower);
  if(m.field_78113_g!=null && entry.isDual()) blend(m.field_78113_g,pitch,yaw,lower);
  else if(Sample.twoHanded(s)&&m.field_78113_g!=null) blend(m.field_78113_g,pitch+.035f,yaw+.96f,lower);
 }
 private static void blend(ModelRenderer limb,float x,float y,float towardRest){
  limb.field_78795_f=x+(limb.field_78795_f-x)*towardRest;
  limb.field_78796_g=y+(limb.field_78796_g-y)*towardRest;
  limb.field_78808_h*=towardRest;
 }
}
