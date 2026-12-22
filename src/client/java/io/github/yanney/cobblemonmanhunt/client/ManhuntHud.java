package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Le tableau de partie, en bas à droite : chrono, légendaires du chassé en Poké Balls, flèches vers les cibles et
 * état des actions. Un voile rouge bat au bord de l'écran du chassé quand un chasseur approche.
 */
final class ManhuntHud {
    private static final int W = 148, LINE = 11;
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
    private static final String[] POWERS = {"pisteur", "braconnier", "costaud"};

    private ManhuntHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        HudPayload hud = ClientGameState.hud;
        if (hud == null || mc.player == null || mc.options.hideGui) return;
        // Pendant un combat, la place est au journal de combat de Cobblemon.
        if (ClientGameState.inBattle()) return;
        redVeil(g);
        if (ClientGameState.hudVisible) board(g, mc, hud);
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("hud.cobblemonmanhunt." + key, args);
    }

    private static void board(GuiGraphics g, Minecraft mc, HudPayload hud) {
        Font font = mc.font;
        List<Component> lines = lines(mc, hud);
        int balls = hud.goal() <= 10 ? 14 : LINE;
        int h = 17 + balls + lines.size() * LINE + 3;
        int x = g.guiWidth() - W - 4, y = g.guiHeight() - h - 4;
        boolean prey = hud.role() == HudPayload.PREY;
        int border = prey ? 0xA040C0FF : 0xA0FF4040;
        g.fill(x, y, x + W, y + h, 0xE0100010);
        g.renderOutline(x, y, W, h, border);
        Component title = hud.role() == HudPayload.HUNTER && hud.power() >= 0
                ? Component.translatable("role.cobblemonmanhunt." + POWERS[hud.power()]) : t(prey ? "prey" : "watcher");
        g.drawString(font, title.copy().withStyle(prey ? ChatFormatting.AQUA : ChatFormatting.RED, ChatFormatting.BOLD), x + 5, y + 5, 0xFFFFFFFF);
        String time = hud.phase() == HudPayload.PHASE_STADIUM ? "⚔" : clock(hud.secondsLeft());
        g.drawString(font, time, x + W - 5 - font.width(time), y + 5, hud.secondsLeft() <= 60 ? 0xFFFF5555 : 0xFFFFFFFF);
        g.fill(x + 4, y + 15, x + W - 4, y + 16, 0x40FFFFFF);
        int ly = y + 18;
        if (hud.goal() <= 10) {
            for (int i = 0; i < hud.goal(); i++) ball(g, x + 11 + i * 13, ly + 5, i < hud.legends());
        } else {
            g.drawString(font, t("legends", hud.legends(), hud.goal()), x + 5, ly, 0xFFFFFFFF);
        }
        ly += balls;
        for (Component c : lines) {
            g.drawString(font, font.plainSubstrByWidth(c.getString(), W - 10), x + 5, ly, color(c));
            ly += LINE;
        }
    }

    private static int color(Component c) {
        return c.getStyle().getColor() == null ? 0xFFFFFFFF : 0xFF000000 | c.getStyle().getColor().getValue();
    }

    private static List<Component> lines(Minecraft mc, HudPayload hud) {
        List<Component> out = new ArrayList<>();
        if (hud.phase() == HudPayload.PHASE_STADIUM) {
            out.add(t("opponents", hud.opponents()).copy().withStyle(ChatFormatting.GOLD));
            return out;
        }
        if (hud.truceLeft() > 0) out.add(t("truce", clock(hud.truceLeft())).copy().withStyle(ChatFormatting.GREEN));
        for (HudPayload.Marker m : hud.markers()) {
            out.add(Component.literal(arrow(mc, m) + " " + distance(mc, m) + " m  " + m.name().getString())
                    .withStyle(m.kind() == HudPayload.LEGEND ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.YELLOW));
        }
        if (hud.finishIn() > 0) out.add(t("finish", hud.finishIn()).copy().withStyle(ChatFormatting.RED));
        if (hud.counterLeft() > 0) {
            out.add(t("counter", clock(hud.counterLeft())).copy().withStyle(ChatFormatting.AQUA));
        } else if (hud.trackerIn() >= 0) {
            out.add(t("tracker", hud.trackerIn()).copy().withStyle(ChatFormatting.GRAY));
        }
        if (hud.blockedFor() > 0) {
            out.add(t(hud.role() == HudPayload.PREY ? "respite" : "blocked", clock(hud.blockedFor())).copy().withStyle(ChatFormatting.GREEN));
        } else if (hud.role() == HudPayload.HUNTER && hud.truceLeft() == 0) {
            out.add(t("challenge", key(CobblemonManhuntClient.CHALLENGE)).copy().withStyle(ChatFormatting.WHITE));
        }
        if (hud.decoys() > 0) out.add(t("decoys", key(CobblemonManhuntClient.DECOY), hud.decoys()).copy().withStyle(ChatFormatting.WHITE));
        if (hud.counterReady()) out.add(t("counter_ready", key(CobblemonManhuntClient.COUNTER)).copy().withStyle(ChatFormatting.AQUA));
        return out;
    }

    private static String key(net.minecraft.client.KeyMapping k) {
        return k.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT);
    }

    private static int distance(Minecraft mc, HudPayload.Marker m) {
        double dx = m.x() + 0.5 - mc.player.getX(), dz = m.z() + 0.5 - mc.player.getZ();
        return (int) Math.sqrt(dx * dx + dz * dz);
    }

    /** Flèche relative au regard : ↑ = droit devant. */
    private static String arrow(Minecraft mc, HudPayload.Marker m) {
        double dx = m.x() + 0.5 - mc.player.getX(), dz = m.z() + 0.5 - mc.player.getZ();
        float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float turn = Mth.wrapDegrees(target - mc.player.getYRot());
        return ARROWS[Math.floorMod(Math.round(turn / 45f), 8)];
    }

    /** Poké Ball pleine (légendaire obtenu) ou grisée. */
    private static void ball(GuiGraphics g, int cx, int cy, boolean full) {
        if (full) {
            McGui.pokeball(g, cx, cy, 5);
            return;
        }
        for (int dy = -5; dy <= 5; dy++) {
            int half = (int) Math.sqrt(25 - dy * dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, Math.abs(dy) <= 1 ? 0xFF202024 : 0xFF46464F);
        }
    }

    private static void redVeil(GuiGraphics g) {
        int alpha = (int) (Heartbeat.pulse() * 110);
        if (alpha < 4) return;
        int color = alpha << 24 | 0xC00000;
        int w = g.guiWidth(), h = g.guiHeight(), depth = h / 5;
        g.fillGradient(0, 0, w, depth, color, 0x00C00000);
        g.fillGradient(0, h - depth, w, h, 0x00C00000, color);
    }

    static String clock(int seconds) {
        seconds = Math.max(0, seconds);
        return String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
