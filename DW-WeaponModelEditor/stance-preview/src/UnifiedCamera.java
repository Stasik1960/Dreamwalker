package stance;

import handmadeguns.event.HMGEventZoom;
import net.minecraft.client.Minecraft;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;

/** Camera context scoped to one selected first-person item on the render thread. */
public final class UnifiedCamera {
    private static Item activeItem;

    static Item enter(ItemStack stack) {
        Item previous = activeItem;
        activeItem = stack.func_77973_b();
        return previous;
    }

    static void leave(Item previous) { activeItem = previous; }
    private static boolean scoped(ItemStack stack) {
        return activeItem != null && stack != null && activeItem == stack.func_77973_b();
    }

    public static void setup(Minecraft client, float partialTick, ItemStack stack) {
        if (!scoped(stack)) HMGEventZoom.setUp3DView(client,partialTick);
    }

    public static void scale(float x,float y,float z,ItemStack stack) {
        if (!scoped(stack)) GL11.glScalef(x,y,z);
    }
}
