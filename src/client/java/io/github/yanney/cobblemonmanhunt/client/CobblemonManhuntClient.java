package io.github.yanney.cobblemonmanhunt.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.yanney.cobblemonmanhunt.network.ActionPayload;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import io.github.yanney.cobblemonmanhunt.network.NoticePayload;
import io.github.yanney.cobblemonmanhunt.network.OpenSetupPayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class CobblemonManhuntClient implements ClientModInitializer {
    static final KeyMapping CHALLENGE = key("challenge", GLFW.GLFW_KEY_G);
    static final KeyMapping DECOY = key("decoy", GLFW.GLFW_KEY_V);
    static final KeyMapping COUNTER = key("counter", GLFW.GLFW_KEY_K);
    static final KeyMapping HUD = key("hud", GLFW.GLFW_KEY_H);

    private static KeyMapping key(String id, int code) {
        return new KeyMapping("key.cobblemonmanhunt." + id, InputConstants.Type.KEYSYM, code, "key.categories.cobblemonmanhunt");
    }

    @Override
    public void onInitializeClient() {
        BattleKey.register();
        ClientPlayNetworking.registerGlobalReceiver(OpenSetupPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new SetupScreen(payload))));
        ClientPlayNetworking.registerGlobalReceiver(HudPayload.TYPE, (payload, context) ->
                context.client().execute(() -> ClientGameState.onHud(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Scenes.play(payload);
                    BrollMarks.scene(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(NoticePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Notices.add(payload);
                    BrollMarks.notice(payload);
                }));
        for (KeyMapping k : new KeyMapping[]{CHALLENGE, DECOY, COUNTER, HUD}) KeyBindingHelper.registerKeyBinding(k);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            send(CHALLENGE, ActionPayload.CHALLENGE);
            send(DECOY, ActionPayload.DECOY);
            send(COUNTER, ActionPayload.COUNTER_HUNT);
            while (HUD.consumeClick()) ClientGameState.toggleHud();
            Heartbeat.tick(client);
            ManhuntHud.tick();
        });
        HudRenderCallback.EVENT.register(ManhuntHud::render);
        HudRenderCallback.EVENT.register(Scenes::render);
        WorldRenderEvents.LAST.register(ManhuntHud::captureCamera);
        WorldRenderEvents.AFTER_ENTITIES.register(LegendBeam::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientGameState.disconnect());
    }

    private static void send(KeyMapping key, int action) {
        while (key.consumeClick()) {
            if (ClientGameState.hud != null && ClientPlayNetworking.canSend(ActionPayload.TYPE)) {
                ClientPlayNetworking.send(new ActionPayload(action));
            }
        }
    }
}
