package stance;

import cpw.mods.fml.client.registry.ClientRegistry;
import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.InputEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import handmadeguns.items.guns.HMGItem_Unified_Guns;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class ActionClient {
    private static final KeyBinding RELOAD = new KeyBinding("key.dwpose.reload",Keyboard.KEY_R,"key.categories.gameplay");
    private static final WeakHashMap<ItemStack,long[]> seen = new WeakHashMap<ItemStack,long[]>();
    private static EntityPlayer lastPlayer;
    private static int lastShotTick, lastReloadTick;

    static void install() {
        RenderingRegistry.registerEntityRenderingHandler(ActionProjectile.class,new ActionProjectileRenderer());
        ClientRegistry.registerKeyBinding(RELOAD);
        ActionClient input = new ActionClient();
        FMLCommonHandler.instance().bus().register(input);
        MinecraftForge.EVENT_BUS.register(input);
    }

    public static boolean suppressClick() {
        Minecraft mc = Minecraft.func_71410_x();
        if (mc.field_71462_r != null || mc.field_71439_g == null || !Sample.selected(mc.field_71439_g.func_70694_bm())) return false;
        ItemStack stack=mc.field_71439_g.func_70694_bm(); Catalog e=Sample.entry(stack);
        return !(Sample.raised(stack) && e.id.equals("M1943 Shovel"));
    }
    private static void send(int action) {
        if (!suppressClick()) return;
        EntityPlayer player = Minecraft.func_71410_x().field_71439_g;
        if (lastPlayer != player) {
            lastPlayer = player;
            lastShotTick = lastReloadTick = -1;
        }
        int tick = player.field_70173_aa;
        if (action == 1) {
            if (lastShotTick == tick) return;
            lastShotTick = tick;
        } else {
            if (lastReloadTick == tick) return;
            lastReloadTick = tick;
        }
        Actions.channel.sendToServer(new Actions.Message(action,player.field_71071_by.field_70461_c));
    }
    public static boolean click() {
        if (!suppressClick()) return false;
        EntityPlayer player = Minecraft.func_71410_x().field_71439_g;
        Catalog entry = Sample.entry(player.func_70694_bm());
        if (Sample.raised(player.func_70694_bm()) && Actions.melee(entry)) {
            net.minecraft.util.MovingObjectPosition hit=Minecraft.func_71410_x().field_71476_x;
            if (hit == null || hit.field_72313_a != net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) return false;
            player.func_71038_i();
            return true;
        }
        send(1);
        return true;
    }
    // 1.7 stores one binding per key code. HMG can register the same mouse
    // button or R after vanilla. Observe physical edges as well as bound actions.
    private void press(int code) {
        if (!suppressClick()) return;
        if (Actions.melee(Sample.entry(Minecraft.func_71410_x().field_71439_g.func_70694_bm()))) return;
        if (code == RELOAD.func_151463_i()) send(2);
        else if (code == Minecraft.func_71410_x().field_71474_y.field_74312_F.func_151463_i()) send(1);
    }
    @SubscribeEvent public void mouse(MouseEvent event) {
        if (event.button >= 0 && event.buttonstate) press(event.button-100);
    }
    @SubscribeEvent public void keyboard(InputEvent.KeyInputEvent event) {
        if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) press(Keyboard.getEventKey());
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!suppressClick()) {
            if (Minecraft.func_71410_x().field_71439_g == null) lastPlayer = null;
            while (RELOAD.func_151468_f()) { }
            return;
        }
        if (RELOAD.func_151468_f()) send(2);
        Minecraft mc = Minecraft.func_71410_x();
        KeyBinding attack = mc.field_71474_y.field_74312_F;
        int code = attack.func_151463_i();
        boolean physicallyHeld = code<0 && code>=-100 && code+100<Mouse.getButtonCount()
                ? Mouse.isButtonDown(code+100) : code>0 && code<Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(code);
        if (!Actions.melee(Sample.entry(mc.field_71439_g.func_70694_bm())) && Actions.meta(mc.field_71439_g.func_70694_bm())[5] != 0 && (attack.func_151470_d() || physicallyHeld)) send(1);
    }

    public static ItemStack renderStack(ItemStack stack) {
        int[] m = Actions.meta(stack);
        if (m==null || !(stack.func_77973_b() instanceof HMGItem_Unified_Guns) || stack.func_77978_p()==null) return stack;
        Minecraft mc = Minecraft.func_71410_x();
        if (mc.field_71441_e == null) return stack;
        NBTTagCompound original = stack.func_77978_p();
        long now = mc.field_71441_e.func_82737_E();
        long stamp = original.func_74763_f("DWActionStart");
        int duration = original.func_74762_e(Actions.DURATION);
        long age = now - stamp;
        // Very short recoil may arrive one tick after the server has finished it.
        // Expired actions on a re-equipped item must stay expired.
        if (duration <= 0 || age > duration + 2L || age < -20) return stack;
        long[] state = seen.get(stack);
        if (state == null || state[0] != stamp) {
            long start = duration <= 3 ? now : Math.min(stamp,now);
            state = new long[]{stamp,start};
            seen.put(stack,state);
        }
        long elapsed = now-state[1];
        if (elapsed<0 || elapsed>=duration) return stack;
        ItemStack copy = stack.func_77946_l();
        NBTTagCompound n = copy.func_77978_p();
        if (original.func_74767_n("DWActionReload")) {
            n.func_74757_a("IsReloading",true);
            n.func_74768_a("RloadTime",(int)elapsed);
        } else if (m[2]>0) {
            n.func_74768_a("CockingTime",Math.max(1,(int)elapsed));
        } else {
            n.func_74757_a("Recoiled",false);
            n.func_74774_a("Bolt",(byte)Math.max(1,Math.min(127,m[4]-(int)elapsed)));
        }
        return copy;
    }
}
