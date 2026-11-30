package stance;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
public final class ActionProjectileRenderer extends Render {
 public void func_76986_a(Entity e,double x,double y,double z,float yaw,float partial){
  GL11.glPushMatrix();GL11.glTranslated(x,y,z);GL11.glRotatef(-this.field_76990_c.field_78735_i,0,1,0);GL11.glRotatef(this.field_76990_c.field_78732_j,1,0,0);GL11.glDisable(GL11.GL_TEXTURE_2D);GL11.glColor4f(.06f,.06f,.06f,1f);
  GL11.glBegin(GL11.GL_TRIANGLE_FAN);GL11.glVertex3f(0,0,0);for(int i=0;i<=16;i++){double a=i*Math.PI/8;GL11.glVertex3d(Math.cos(a)*.045,Math.sin(a)*.045,0);}GL11.glEnd();GL11.glColor4f(1,1,1,1);GL11.glEnable(GL11.GL_TEXTURE_2D);GL11.glPopMatrix();
 }
 protected ResourceLocation func_110775_a(Entity e){return null;}
}
