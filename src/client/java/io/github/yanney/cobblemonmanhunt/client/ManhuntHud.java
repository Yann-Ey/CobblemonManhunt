package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.client.FairGui.Sprite;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ce qui s'affiche par-dessus le jeu pendant une partie, sans panneau :
 * <ul>
 *   <li>en bas à droite, l'heure, puis la tête du chassé et ses légendaires en Poké Balls ;</li>
 *   <li>au-dessus, ce qui se passe maintenant (trêve, traqueur, répit…) et les touches quand elles deviennent utiles ;</li>
 *   <li>dans le monde, le légendaire et les joueurs traqués avec leur distance ;</li>
 *   <li>en haut, la barre du légendaire quand on est près de lui.</li>
 * </ul>
 * Un voile rouge bat au bord de l'écran du chassé quand un chasseur approche. La touche H cache tout.
 * En jeu, ni bois ni cadre : la fête foraine est réservée au menu.
 */
final class ManhuntHud {
    private static final String[] POWERS = {"pisteur", "braconnier", "costaud"};
    /** Au-delà, les Poké Balls prendraient trop de place : on écrit le nombre. */
    private static final int MAX_BALLS = 10;
    /** Durée d'affichage d'une touche qui vient de devenir utile ; ensuite, elle se relit avec Tab. */
    private static final int HINT_TICKS = 200;
    /** Zone où un repère peut suivre sa cible : à gauche il y a l'équipe Cobblemon, en bas la barre d'objets. */
    private static final int LEFT = 60, RIGHT = 24, TOP = 48, BOTTOM = 64;
    private static final int GREEN = 0xFF9BE08A;

    /** Caméra de la dernière image, pour savoir où une position du monde tombe sur l'écran. */
    private static final Matrix4f VIEW = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;
    /** Depuis combien de ticks chaque touche est utilisable (0 : elle ne l'est pas). */
    private static int challengeFor, decoyFor, counterFor;
    /** Arrivée de la barre de boss (0 : pas de boss), dernière image, jauge affichée et trace de ce qui vient d'être perdu. */
    private static long bossSince, bossLast;
    private static float bossHealth, bossGhost;

    private record Line(String text, int color) {}

    private ManhuntHud() {}

    static void captureCamera(WorldRenderContext context) {
        if (ClientGameState.hud == null) return;
        VIEW.set(context.projectionMatrix()).mul(context.positionMatrix());
        camera = context.camera().getPosition();
    }

    static void tick() {
        HudPayload hud = ClientGameState.hud;
        boolean hunt = hud != null && hud.phase() == HudPayload.PHASE_HUNT && hud.truceLeft() == 0;
        boolean hunter = hunt && hud.role() == HudPayload.HUNTER;
        boolean counter = hunt && hud.role() == HudPayload.PREY && hud.counterLeft() > 0;
        challengeFor = (hunter || counter) && hud.blockedFor() == 0 ? challengeFor + 1 : 0;
        decoyFor = hunt && hud.decoys() > 0 ? decoyFor + 1 : 0;
        counterFor = hunt && hud.counterReady() ? counterFor + 1 : 0;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || !ClientGameState.hudVisible || Scenes.playing()) return;
        // Pendant un combat, l'interface de Cobblemon prend toute la place.
        if (ClientGameState.inBattle()) return;
        HudPayload hud = ClientGameState.hud;
        if (hud != null) redVeil(g);
        Notices.render(g, mc.font);
        if (hud == null) {
            bossSince = 0;
            return;
        }
        renderBoss(g, mc.font, hud);
        renderStatus(g, mc, hud, mc.options.keyPlayerList.isDown());
        for (HudPayload.Marker m : hud.markers()) renderMarker(g, mc, m, delta.getGameTimeDeltaPartialTick(false));
    }

    private static String t(String key, Object... args) {
        return Component.translatable("hud.cobblemonmanhunt." + key, args).getString();
    }

    // ---------------------------------------------------------------- en bas à droite

    private static void renderStatus(GuiGraphics g, Minecraft mc, HudPayload hud, boolean details) {
        Font font = mc.font;
        int right = g.guiWidth() - 6, y = g.guiHeight() - 17;
        int x = right;
        if (hud.goal() <= MAX_BALLS) {
            x -= hud.goal() * 11 - 2;
            for (int i = 0; i < hud.goal(); i++) {
                FairGui.sprite(g, i < hud.legends() ? Sprite.SMALL_BALL : Sprite.EMPTY_BALL, x + i * 11, y + 1);
            }
        } else {
            String count = hud.legends() + "/" + hud.goal();
            x -= font.width(count);
            FairGui.text(g, font, count, x, y + 2, FairGui.CREAM);
            x -= 12;
            FairGui.sprite(g, Sprite.SMALL_BALL, x, y + 1);
        }
        if (!hud.prey().isEmpty()) {
            x -= 15;
            FairGui.face(g, hud.prey(), x, y, 1);
        }
        // Le cœur du chassé bat quand un chasseur approche.
        if (hud.heartbeat() > 0) FairGui.sprite(g, Sprite.HEART, x - 13, y + 2 - Math.round(2 * Heartbeat.pulse()));
        y -= 11;
        boolean stadium = hud.phase() == HudPayload.PHASE_STADIUM;
        String time = stadium ? t("opponents", hud.opponents()) : clock(hud.secondsLeft());
        FairGui.text(g, font, time, right - font.width(time), y,
                stadium ? FairGui.YELLOW : hud.secondsLeft() <= 60 ? FairGui.RED : FairGui.CREAM);
        y -= 2;
        for (Line l : stadium ? List.<Line>of() : lines(hud, details)) {
            y -= 11;
            FairGui.text(g, font, l.text, right - font.width(l.text), y, l.color);
        }
    }

    /** De bas en haut : ce qui presse le plus, le traqueur, puis les touches. */
    private static List<Line> lines(HudPayload hud, boolean details) {
        List<Line> out = new ArrayList<>();
        boolean prey = hud.role() == HudPayload.PREY;
        if (hud.finishIn() > 0) out.add(new Line(t("finish", hud.finishIn()), FairGui.RED));
        else if (hud.truceLeft() > 0) out.add(new Line(t("truce", clock(hud.truceLeft())), GREEN));
        else if (hud.counterLeft() > 0) out.add(new Line(t("counter", clock(hud.counterLeft())), FairGui.BLUE_SKY));
        if (hud.blockedFor() > 0) {
            out.add(new Line(t(prey ? "respite" : "blocked", clock(hud.blockedFor())), GREEN));
        }
        if (hud.counterLeft() == 0 && hud.trackerIn() >= 0) out.add(new Line(t("tracker", hud.trackerIn()), FairGui.CREAM));
        hint(out, details, challengeFor, "challenge", CobblemonManhuntClient.CHALLENGE);
        hint(out, details, decoyFor, "decoys", CobblemonManhuntClient.DECOY, hud.decoys());
        hint(out, details, counterFor, "counter_ready", CobblemonManhuntClient.COUNTER);
        if (details && hud.power() >= 0) {
            out.add(new Line(Component.translatable("role.cobblemonmanhunt." + POWERS[hud.power()]).getString(), FairGui.CREAM));
        }
        return out;
    }

    private static void hint(List<Line> out, boolean details, int usableFor, String text, KeyMapping key, Object... args) {
        if (usableFor == 0 || !details && usableFor > HINT_TICKS) return;
        String name = key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
        out.add(new Line("[" + name + "] " + t(text, args), FairGui.YELLOW));
    }

    // ---------------------------------------------------------------- barre de boss

    /** Portrait rond, nom, niveau et jauge en gélule, en haut au centre ; elle descend quand le boss arrive. */
    private static void renderBoss(GuiGraphics g, Font font, HudPayload hud) {
        if (hud.boss().isEmpty()) {
            bossSince = 0;
            return;
        }
        HudPayload.Boss boss = hud.boss().get();
        long now = Util.getMillis();
        float health = boss.health() / 1000f;
        if (bossSince == 0) {
            bossSince = now;
            bossHealth = bossGhost = 0;
        }
        float t = (now - bossSince) / 1000f, step = Math.min(.1f, (now - bossLast) / 1000f);
        bossLast = now;
        // La jauge se remplit à l'arrivée, puis suit les PV ; la partie perdue s'efface plus lentement.
        if (t > .3f) bossHealth = Mth.approach(bossHealth, health, step * 1.6f);
        bossGhost = Math.max(bossHealth, bossGhost - step * .35f);
        int x = g.guiWidth() / 2 - 84, y = Math.round(-44 + 50 * Scenes.overshoot(t / .42f));
        ScenePayload.Mon mon = boss.mon();
        FairGui.gauge(g, x + 30, y + 17, 138, 9, bossHealth, bossGhost, 0xFFD07AF0, 0xFF9A3FD0, 0xFF64208F);
        FairGui.round(g, x, y, 36, 36, 10, FairGui.INK);
        FairGui.round(g, x + 1, y + 1, 34, 34, 9, mon.shiny() ? 0xFFFFD45A : FairGui.CREAM);
        PokeArt.of(mon).head(g, x + 2, y + 2, 8);
        String level = String.valueOf(mon.level());
        FairGui.text(g, font, font.plainSubstrByWidth(mon.name().getString(), 120 - font.width(level)), x + 40, y + 6, FairGui.CREAM);
        FairGui.text(g, font, level, x + 166 - font.width(level), y + 6, FairGui.YELLOW);
        if (mon.shiny()) FairGui.sprite(g, Sprite.SPARKLE, x + 27, y - 4);
    }

    // ---------------------------------------------------------------- repères dans le monde

    /** Étincelle au-dessus du légendaire, tête au-dessus d'un joueur (sa dernière position connue), et la distance dessous. */
    private static void renderMarker(GuiGraphics g, Minecraft mc, HudPayload.Marker m, float partial) {
        boolean legend = m.kind() == HudPayload.LEGEND;
        Vec3 at = new Vec3(m.x() + 0.5, m.y() + (legend ? 3 : 2.3), m.z() + 0.5);
        String value = Math.round(at.distanceTo(mc.player.getEyePosition(partial))) + " m";
        Vec3 rel = at.subtract(camera);
        Vector4f clip = VIEW.transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1));
        float w = Math.max(0.01f, Math.abs(clip.w));
        int half = mc.font.width(value) / 2 + 2;
        int left = LEFT + half, right = g.guiWidth() - RIGHT - half;
        float px = (clip.x / w + 1) / 2 * g.guiWidth(), py = (1 - clip.y / w) / 2 * g.guiHeight() - 26;
        // Derrière nous : le repère va sur le bord du côté où il faut tourner.
        if (clip.w <= 0) px = clip.x < 0 ? -1 : g.guiWidth() + 1;
        int x = Mth.clamp(Math.round(px), left, right);
        int y = clip.w <= 0 ? g.guiHeight() / 2 - 40 : Mth.clamp(Math.round(py), TOP, g.guiHeight() - BOTTOM);
        y = Notices.below(x + half + 12, y, 25);
        if (legend) FairGui.sprite(g, Sprite.SPARKLE, x - 6, y);
        else FairGui.face(g, m.name().getString(), x - 5, y + 2, 1);
        FairGui.centered(g, mc.font, value, x, y + 15, legend ? FairGui.YELLOW : FairGui.RED);
        if (px < left) arrow(g, x - half - 6, y + 9, -1);
        else if (px > right) arrow(g, x + half + 6, y + 9, 1);
    }

    /** Pointe de flèche cernée d'encre, vers la gauche (-1) ou la droite (1). */
    private static void arrow(GuiGraphics g, int x, int cy, int dir) {
        for (int border = 1; border >= 0; border--) {
            for (int i = -border; i <= 4 + border; i++) {
                int reach = Math.max(0, 4 - i) + border, cx = x + dir * i;
                g.fill(cx, cy - reach, cx + 1, cy + reach + 1, border == 1 ? FairGui.INK : FairGui.YELLOW);
            }
        }
    }

    // ---------------------------------------------------------------- danger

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
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
