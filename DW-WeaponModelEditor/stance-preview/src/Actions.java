package stance;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.*;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.util.Vec3;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import handmadeguns.items.guns.HMGItem_Unified_Guns;

public final class Actions {
    static final int BOW_RELEASE_TICK=16;
    static final String KIND="DWActionKind", TIME="DWActionTime", DURATION="DWActionDuration";
    static final Map<String, int[]> META = load();
    static SimpleNetworkWrapper channel;
    static boolean bow(Catalog e) { return e != null && e.id.startsWith("dw_wildwest_bow_"); }
    static boolean crossbow(Catalog e) { return e != null && e.id.startsWith("dw_wildwest_crossbow_"); }
    static boolean throwable(Catalog e) {
        return e != null && (e.renderer.endsWith("RenderGrenade") || e.renderer.endsWith("RenderFragGrenade") || e.id.equals("tg_stiel_granate") || e.id.equals("tg_frag_grenade")
                || e.id.equals("dw_wildwest_grenade") || e.id.equals("HGR_sample")
                || e.id.equals("Stielhandgranate Concentrated Charge") || e.id.equals("M26")
                || e.id.equals("dw_wildwest_fire_prop") || e.id.equals("dw_wildwest_tnt_prop"));
    }
    static boolean melee(Catalog e) {
        return e != null && (e.id.equals("LongSword") || e.id.equals("byfrou01_Bayonet")
                || e.id.equals("M1943 Shovel") || e.id.equals("dw_wildwest_newspaper")
                || e.id.equals("tg_power_hammer") || e.id.equals("tg_power_hammer_adv") || e.id.equals("tg_chainsaw"));
    }
    private static final Map<EntityPlayerMP, PendingBow> bows = new HashMap<EntityPlayerMP, PendingBow>();
    private static final class PendingBow {
        final ItemStack stack; final int slot; final long release;
        PendingBow(ItemStack s,int i,long t) { stack=s; slot=i; release=t; }
    }
    private static void arrow(EntityPlayerMP p, ItemStack stack) {
        World world = p.field_70170_p;
        EntityArrow arrow = new EntityArrow(world,p,1.0F);
        arrow.field_70251_a=0;
        if (world.func_72838_d(arrow) && !playShotSound(p, stack, Sample.entry(stack))) {
            float pitch = 1.0F / (world.field_73012_v.nextFloat() * 0.4F + 1.2F) + 0.5F;
            world.func_72956_a(p, "random.bow", 1.0F, pitch);
        }
    }

    private static boolean playShotSound(EntityPlayerMP p, ItemStack stack, Catalog entry) {
        if (stack.func_77973_b() instanceof HMGItem_Unified_Guns) {
            HMGItem_Unified_Guns gun = (HMGItem_Unified_Guns) stack.func_77973_b();
            String sound = gun.gunInfo.soundbase;
            if (sound != null && !sound.isEmpty()) {
                p.field_70170_p.func_72956_a(p, sound, gun.gunInfo.soundbaselevel, gun.gunInfo.soundspeed);
                return true;
            }
        }
        if (entry.isTechGun() && !entry.fireSound.isEmpty()) {
            p.field_70170_p.func_72956_a(p, entry.fireSound, 1.0F, 1.0F);
            return true;
        }
        return false;
    }
    private static void throwItem(EntityPlayerMP p, ItemStack stack) {
        ItemStack thrown=stack.func_77946_l(); thrown.field_77994_a=1;
        EntityItem item=new EntityItem(p.field_70170_p,p.field_70165_t,p.field_70163_u+p.func_70047_e()-0.2,p.field_70161_v,thrown);
        Vec3 look=p.func_70040_Z();
        item.field_70159_w=look.field_72450_a*0.8; item.field_70181_x=look.field_72448_b*0.8+0.1; item.field_70179_y=look.field_72449_c*0.8;
        item.field_70292_b=20;
        if (p.field_70170_p.func_72838_d(item) && !p.field_71075_bZ.field_75098_d) {
            if (--stack.field_77994_a <= 0) p.field_71071_by.func_70299_a(p.field_71071_by.field_70461_c,null);
        }
    }
    private static final java.util.concurrent.ConcurrentMap<EntityPlayerMP, Request> queue = new java.util.concurrent.ConcurrentHashMap<EntityPlayerMP, Request>();
    private static final class Request { final EntityPlayerMP player; final int kind, slot; Request(EntityPlayerMP p,int k,int s){player=p;kind=k;slot=s;} }
    static void install() {
        cpw.mods.fml.common.registry.EntityRegistry.registerModEntity(ActionProjectile.class,"dw_action_projectile",0,Sample.instance,64,1,true);
        channel=NetworkRegistry.INSTANCE.newSimpleChannel("dwposeactions");
        channel.registerMessage(Handler.class, Message.class, 0, Side.SERVER);
        FMLCommonHandler.instance().bus().register(new Actions());
    }
    static int[] meta(ItemStack s) { Catalog e=Sample.entry(s); return e==null?null:META.get(e.id); }
    private static Map<String,int[]> load() {
        Map<String,int[]> map=new HashMap<String,int[]>();
        read(map, "/stance/actions.tsv", false);
        read(map, "/stance/techguns-actions.tsv", true);
        return map;
    }
    private static void read(Map<String,int[]> map, String file, boolean optional) {
        InputStream source = Actions.class.getResourceAsStream(file);
        if (source == null && optional) return;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(source,StandardCharsets.UTF_8))) {
            String line; while((line=r.readLine())!=null){String[] a=line.split("\\t");if(a.length!=7)throw new IllegalStateException("Bad action metadata");int[] v=new int[6];for(int i=0;i<6;i++)v[i]=Integer.parseInt(a[i+1]);if(map.put(a[0],v)!=null)throw new IllegalStateException("Duplicate action metadata");}
        } catch(IOException ex){throw new IllegalStateException(ex);}
    }
    public static final class Message implements IMessage {
        int kind,slot;
        public Message() {} Message(int k,int s){kind=k;slot=s;}
        public void fromBytes(ByteBuf b){kind=b.readUnsignedByte();slot=b.readUnsignedByte();}
        public void toBytes(ByteBuf b){b.writeByte(kind);b.writeByte(slot);}
    }
    public static final class Handler implements IMessageHandler<Message,IMessage> {
        public IMessage onMessage(Message m,MessageContext c){ if((m.kind==1||m.kind==2)&&m.slot<9) queue.putIfAbsent(c.getServerHandler().field_147369_b,new Request(c.getServerHandler().field_147369_b,m.kind,m.slot));return null; }
    }
    @SubscribeEvent public void tick(TickEvent.ServerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END)return;
        for (Request request : queue.values()) if(queue.remove(request.player,request)) accept(request);
        for (Iterator<Map.Entry<EntityPlayerMP, PendingBow>> it=bows.entrySet().iterator();it.hasNext();) {
            Map.Entry<EntityPlayerMP, PendingBow> entry=it.next(); EntityPlayerMP p=entry.getKey(); PendingBow b=entry.getValue();
            if (p.field_70128_L || p.field_71071_by.field_70461_c!=b.slot || p.func_70694_bm()!=b.stack || !Sample.raised(b.stack)) { it.remove(); continue; }
            if (p.field_70170_p.func_82737_E()>=b.release) { arrow(p, b.stack); it.remove(); }
        }
    }
    private void accept(Request r) {
        EntityPlayerMP p=r.player;
        if(p.field_70128_L||p.field_71071_by.field_70461_c!=r.slot)return;
        ItemStack s=p.func_70694_bm(); int[] m=meta(s); if(m==null || !Sample.raised(s))return;
        Catalog entry = Sample.entry(s); if (melee(entry) || (r.kind==2 && (bow(entry)||crossbow(entry)||throwable(entry)))) return;
        if(s.func_77978_p()==null) {
            if(s.func_77973_b() instanceof HMGItem_Unified_Guns)((HMGItem_Unified_Guns)s.func_77973_b()).checkTags(s);
            else s.func_77982_d(new NBTTagCompound());
        }
        NBTTagCompound n=s.func_77978_p();
        long now=p.field_70170_p.func_82737_E();
        if(now<n.func_74763_f("DWActionUntil"))return;
        int cooldown=r.kind==1?m[0]:m[1];
        if (r.kind==1 && (bow(entry)||crossbow(entry)||throwable(entry))) cooldown=20;
        if(cooldown<=0)return;
        int duration = entry.isTechGun() && r.kind == 1 ? m[3] : cooldown;
        if (r.kind == 1 && entry.isDual()) {
            byte variant = n.func_74771_c("DWActionVariantNext");
            n.func_74774_a("DWActionVariant",variant);
            n.func_74774_a("DWActionVariantNext",(byte)(1-variant));
        }
        n.func_74757_a("DWActionReload",r.kind==2);
        n.func_74768_a("DWActionDuration",duration);
        n.func_74772_a("DWActionUntil",now+cooldown);
        n.func_74772_a("DWActionStart",now);
        if(r.kind==1) {
            if (bow(entry)) bows.put(p,new PendingBow(s,r.slot,now+BOW_RELEASE_TICK));
            else if (crossbow(entry)) arrow(p, s);
            else {
                if (throwable(entry)) throwItem(p,s);
                else { ActionProjectile a=new ActionProjectile(p.field_70170_p,p); p.field_70170_p.func_72838_d(a); }
                playShotSound(p, s, entry);
            }
        } else if(s.func_77973_b() instanceof HMGItem_Unified_Guns) {
            HMGItem_Unified_Guns gun=(HMGItem_Unified_Guns)s.func_77973_b();
            if(gun.gunInfo.soundre!=null&&gun.gunInfo.soundre.length>0&&gun.gunInfo.soundre[0]!=null&&!gun.gunInfo.soundre[0].isEmpty())
                p.field_70170_p.func_72956_a(p,gun.gunInfo.soundre[0],gun.gunInfo.soundrelevel,gun.gunInfo.soundrespeed);
        }
        if (r.kind == 2 && entry.isTechGun() && !entry.reloadSound.isEmpty()) {
            p.field_70170_p.func_72956_a(p, entry.reloadSound, 1f, 1f);
        }
        p.field_71069_bz.func_75142_b();
    }
}
