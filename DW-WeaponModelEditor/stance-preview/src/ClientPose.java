package stance;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import java.nio.FloatBuffer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.IItemRenderer;
import net.minecraftforge.client.MinecraftForgeClient;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

public final class ClientPose {
    private int ticks;
    static void install() { FMLCommonHandler.instance().bus().register(new ClientPose()); }

    @SubscribeEvent public void bind(TickEvent.ClientTickEvent tick) {
        // HMG registers its pack items during startup. The optional Pose Bridge
        // wraps imported swords on client tick 20.
        if (tick.phase != TickEvent.Phase.END || ++ticks < 25) return;
        for (Catalog entry : Catalog.ITEMS.values()) {
            if (entry.isTechGun()) continue;
            Item item = GameRegistry.findItem(entry.mod, entry.id);
            if (item == null) continue;
            IItemRenderer base = MinecraftForgeClient.getItemRenderer(new ItemStack(item), IItemRenderer.ItemRenderType.EQUIPPED);
            if (base == null) continue;
            String name = base.getClass().getName();
            boolean decorated = name.equals("dw.posebridge.client.ClientProxy$Decorator");
            if (!decorated && !name.startsWith("handmadeguns.client.render.")) continue;
            RevolverParts.prepare(entry.id,base);
            MinecraftForgeClient.registerItemRenderer(item, new Attachment(entry, base, decorated && !WesternHeld.hasModel(entry.id) ? entry.decorated : entry.raw));
            System.out.println("[DW Weapon Poses] Bound " + entry.id + " through " + name);
        }
        FMLCommonHandler.instance().bus().unregister(this);
    }

    private static final class Attachment implements IItemRenderer {
        private final IItemRenderer original;
        private final boolean unified;
        private final String item;
        private final boolean western;
        private final FloatBuffer blended = BufferUtils.createFloatBuffer(16);
        private final FloatBuffer[] poses=new FloatBuffer[4];
        Attachment(Catalog catalog, IItemRenderer original,float[][] corrections) {
            this.original=original;
            item=catalog.id;
            western=WesternHeld.hasModel(item);
            String rendererName=original.getClass().getName();
            unified=rendererName.equals("handmadeguns.client.render.HMGRenderItemGun_U_NEW") || rendererName.equals("dw.posebridge.client.ClientProxy$Decorator");
            for(int i=0;i<poses.length;i++){
                FloatBuffer b=BufferUtils.createFloatBuffer(16);
                b.put(corrections[i]);b.flip();poses[i]=b;
            }
        }
        public boolean handleRenderType(ItemStack s,ItemRenderType t){return original.handleRenderType(s,t);}
        public boolean shouldUseRenderHelper(ItemRenderType t,ItemStack s,ItemRendererHelper h){return original.shouldUseRenderHelper(t,s,h);}
        public void renderItem(ItemRenderType t,ItemStack s,Object... args){
            boolean third=t==ItemRenderType.EQUIPPED;
            if(!third&&t!=ItemRenderType.EQUIPPED_FIRST_PERSON){original.renderItem(t,s,args);return;}
            int view = third ? 2 : 0;
            boolean raised = Sample.raised(s);
            FloatBuffer b = poses[view + (raised ? 1 : 0)];
            float lowering = western && raised ? WesternHeld.lowering(item, s) : 0;
            if (lowering > 0) {
                blended.clear();
                for (int i = 0; i < 16; i++) blended.put(b.get(i) * (1 - lowering) + poses[view].get(i) * lowering);
                blended.flip();
                b = blended;
            }
            GL11.glPushMatrix();
            Item previous = !third && unified ? UnifiedCamera.enter(s) : null;
            try{
                if(third&&args.length>1&&args[1] instanceof EntityLivingBase&&Loader.isModLoaded("customplayermodels")){
                    float shift=HandBounds.outerFaceShift((EntityLivingBase)args[1]);
                    GL11.glTranslatef(-.11785113f*shift,0,.11785113f*shift);
                }
                RenderMatrices.apply(b);
                if (western) WesternHeld.draw(item,s,third);
                else original.renderItem(t,unified ? ActionClient.renderStack(s) : s,args);
            }finally{
                if (!third && unified) UnifiedCamera.leave(previous);
                GL11.glPopMatrix();
            }
        }
    }
}