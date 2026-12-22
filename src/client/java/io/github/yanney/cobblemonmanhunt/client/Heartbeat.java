package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Le cœur du chassé bat de plus en plus vite et fort quand un chasseur approche. */
final class Heartbeat {
    private static final int SLOWEST = 40, FASTEST = 8;
    private static int wait;
    /** Force du dernier battement, qui retombe : sert au voile rouge. */
    private static float pulse;

    private Heartbeat() {}

    static void tick(Minecraft client) {
        pulse *= 0.88f;
        HudPayload hud = ClientGameState.hud;
        if (hud == null || hud.heartbeat() <= 0 || client.isPaused() || ClientGameState.inBattle()) {
            wait = 0;
            return;
        }
        if (wait-- > 0) return;
        float near = hud.heartbeat() / 100f;
        wait = Math.round(SLOWEST + (FASTEST - SLOWEST) * near);
        pulse = 0.25f + 0.75f * near;
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.8f + 0.4f * near, 0.4f + 0.6f * near));
    }

    static float pulse() {
        return pulse;
    }
}
