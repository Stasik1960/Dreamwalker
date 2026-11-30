package stance;
import cpw.mods.fml.common.eventhandler.Event;
import java.lang.reflect.Method;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderLivingEvent;

public final class Compat {
    private static RenderPlayer alternate;
    private static final ThreadLocal<RenderPlayer> current = new ThreadLocal<RenderPlayer>();
    private static Method accessGet, getLoader, getLoadedPlayer, getDefinition;
    private static boolean initialized, available;
    private static void initialize() {
        if (initialized) return;
        initialized = true;
        try {
            Class<?> access = Class.forName("com.tom.cpm.shared.MinecraftClientAccess");
            Class<?> loader = Class.forName("com.tom.cpm.shared.definition.ModelDefinitionLoader");
            Class<?> player = Class.forName("com.tom.cpm.shared.config.Player");
            accessGet = access.getMethod("get"); getLoader = access.getMethod("getDefinitionLoader");
            getLoadedPlayer = loader.getMethod("getLoadedPlayer", Object.class);
            getDefinition = player.getMethod("getModelDefinition"); available = true;
        } catch (ReflectiveOperationException e) { available = false; }
    }
    public static Render select(Render original, Entity entity) {
        if (!(entity instanceof EntityPlayer) || !Sample.selected(((EntityPlayer)entity).func_70694_bm()) || !original.getClass().getName().equals("noppes.mpm.client.RenderMPM")) return original;
        initialize(); if (!available) return original;
        try {
            Object access = accessGet.invoke(null); if (access == null) return original;
            Object loader = getLoader.invoke(access); if (loader == null) return original;
            Object profile = getLoadedPlayer.invoke(loader, ((EntityPlayer)entity).func_146103_bH());
            if (profile == null || getDefinition.invoke(profile) == null) return original;
            if (alternate == null) { alternate = new RenderPlayer(); alternate.func_76976_a(RenderManager.field_78727_a); }
            return alternate;
        } catch (ReflectiveOperationException e) { return original; }
    }
    public static void draw(Render render, Entity entity, double x, double y, double z, float yaw, float partial) {
        Render selected = select(render, entity);
        RenderPlayer previous = current.get();
        if (selected == alternate && alternate != null) current.set(alternate); else current.remove();
        try { selected.func_76986_a(entity,x,y,z,yaw,partial); }
        finally { if (previous == null) current.remove(); else current.set(previous); }
    }
    public static boolean bypass(Event event) {
        RenderPlayer r = current.get();
        if (r == null) return false;
        if (event instanceof RenderPlayerEvent) return ((RenderPlayerEvent)event).renderer == r;
        if (event instanceof RenderLivingEvent) return ((RenderLivingEvent)event).renderer == r;
        return false;
    }
}
