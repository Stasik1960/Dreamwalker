package stance;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.world.World;
public final class ActionProjectile extends EntityArrow {
 public ActionProjectile(World world){super(world);field_70251_a=0;}
 public ActionProjectile(World world,EntityLivingBase shooter){super(world,shooter,1.0F);field_70251_a=0;}
 @Override public void func_70071_h_(){double speed=Math.sqrt(field_70159_w*field_70159_w+field_70181_x*field_70181_x+field_70179_y*field_70179_y);if(speed>0.000001)func_70239_b(1.5D/speed);super.func_70071_h_();}
}
