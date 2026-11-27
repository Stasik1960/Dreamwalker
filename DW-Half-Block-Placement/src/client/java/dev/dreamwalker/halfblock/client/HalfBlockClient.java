package dev.dreamwalker.halfblock.client;

import dev.dreamwalker.halfblock.HalfBlockMod;
import dev.dreamwalker.halfblock.Placement;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.option.KeyBinding;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.util.ModelIdentifier;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;

public final class HalfBlockClient implements ClientModInitializer {
    private static boolean enabled;
    private static boolean requested;

    @Override
    public void onInitializeClient() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) ->
                world.isClient && enabled && !player.isSpectator()
                        && Placement.useServerPlacement(world, hit, player.getStackInHand(hand))
                        ? ActionResult.SUCCESS : ActionResult.PASS);
        ModelLoadingPlugin.register(context -> context.modifyModelAfterBake().register((model, info) -> {
            if (model != null && info.id() instanceof ModelIdentifier id
                    && id.getNamespace().equals(HalfBlockMod.ID) && id.getPath().equals("cell")) {
                return new OffsetCellModel(model);
            }
            return model;
        }));
        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.dw_half_block_placement.toggle", InputUtil.Type.KEYSYM,
                InputUtil.UNKNOWN_KEY.getCode(), "category.dw_half_block_placement"));
        ClientPlayNetworking.registerGlobalReceiver(HalfBlockMod.MODE, (client, handler, buf, sender) -> {
            if (buf.readableBytes() != 1) return;
            boolean acknowledged = buf.readBoolean();
            client.execute(() -> {
                if (client.getNetworkHandler() != handler) return;
                enabled = acknowledged;
                if (client.player != null) {
                    client.player.sendMessage(Text.translatable(enabled
                            ? "message.dw_half_block_placement.enabled"
                            : "message.dw_half_block_placement.disabled"), true);
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            enabled = false;
            requested = false;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) {
                if (client.player == null || client.getNetworkHandler() == null) continue;
                if (!ClientPlayNetworking.canSend(HalfBlockMod.TOGGLE)) {
                    client.player.sendMessage(Text.translatable("message.dw_half_block_placement.unavailable"), true);
                    continue;
                }
                PacketByteBuf request = PacketByteBufs.create();
                requested = !requested;
                request.writeBoolean(requested);
                ClientPlayNetworking.send(HalfBlockMod.TOGGLE, request);
            }
        });
    }
}
