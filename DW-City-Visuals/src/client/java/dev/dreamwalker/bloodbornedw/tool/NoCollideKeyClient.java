package dev.dreamwalker.bloodbornedw.tool;

import dev.dreamwalker.bloodbornedw.architecture.NoCollidePlacement;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.BlockItem;
import net.minecraft.text.Text;

public final class NoCollideKeyClient {
    public static KeyBinding KEY;

    private NoCollideKeyClient() {}

    public static void initialize() {
        KEY = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.bloodborne_dw.no_collide",
                InputUtil.Type.KEYSYM, -1, "key.categories.dreamwalker_bb"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (KEY.wasPressed()) {
                if (client.player == null || client.getNetworkHandler() == null || client.currentScreen != null) continue;
                var held = client.player.getMainHandStack();
                if (held.isEmpty() || (!NoCollidePlacement.isModPlacement(held)
                        && held.getItem().getClass() != BlockItem.class)) {
                    client.player.sendMessage(Text.literal("Нужен обычный блок или предмет размещения DreamWalker."), true);
                    continue;
                }
                client.getNetworkHandler().sendChatCommand("bb no-collide");
            }
        });
    }
}
