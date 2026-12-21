package io.github.yanney.cobblemonmanhunt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Faisceau violet au-dessus du légendaire. Dessiné par le client à partir de la position reçue : pas de bloc dans
 * le monde, et visible même quand le légendaire est au-delà de la distance d'affichage (le faisceau est alors
 * rapproché, dans la bonne direction).
 */
final class LegendBeam {
    private static final int PURPLE = 0xFFB04DFF;
    /** Hauteur maximale d'un faisceau de balise en 1.21.1. */
    private static final int HEIGHT = 1024;

    private LegendBeam() {}

    static void render(WorldRenderContext context) {
        HudPayload hud = ClientGameState.hud;
        Minecraft mc = Minecraft.getInstance();
        PoseStack pose = context.matrixStack();
        if (hud == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD || pose == null
                || context.consumers() == null) return;
        Vec3 camera = context.camera().getPosition();
        for (HudPayload.Marker m : hud.markers()) {
            if (m.kind() != HudPayload.LEGEND) continue;
            double dx = m.x() + 0.5 - camera.x, dz = m.z() + 0.5 - camera.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            double max = mc.options.getEffectiveRenderDistance() * 16 * 0.6;
            double k = dist > max ? max / dist : 1;
            pose.pushPose();
            pose.translate(dx * k - 0.5, mc.level.getMinBuildHeight() - camera.y, dz * k - 0.5);
            BeaconRenderer.renderBeaconBeam(pose, context.consumers(), BeaconRenderer.BEAM_LOCATION,
                    context.tickCounter().getGameTimeDeltaPartialTick(false), 1f, mc.level.getGameTime(), 0, HEIGHT,
                    PURPLE, 0.6f, 0.9f);
            pose.popPose();
        }
    }
}
