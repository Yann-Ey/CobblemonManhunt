package io.github.yanney.cobblemonmanhunt.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import io.github.yanney.cobblemonmanhunt.client.FairGui.Sprite;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload.Mon;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload.Side;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Random;

/**
 * Les grands moments, dessinés par-dessus le jeu : écran de duel façon jeux Pokémon, entrée d'un boss, Panthéon des gagnants,
 * et l'enseigne en bois des autres annonces. Les temps sont en images, à {@value #FPS} par seconde.
 */
final class Scenes {
    private static final int FPS = 24;
    private static final int VERSUS_END = ScenePayload.VERSUS_TICKS * FPS / 20, BOSS_END = 96, HALL_END = 216, SIGN_END = 76, COUNT_END = 26;
    /** Le Panthéon attend la fin de l'interface de combat, mais pas éternellement. */
    private static final long MAX_WAIT_MS = 15000;

    private static final int GOLD_LIGHT = 0xFFFFF3C4, GOLD = 0xFFFFC83D, GOLD_LINE = 0xFFFFD45A, WHITE = 0xFFFFFFFF;
    private static final int[] REDS = {0xFFD8483E, 0xFF8A1C2C, 0xFFF07A50}, BLUES = {0xFF3F7FE0, 0xFF1C2F7A, 0xFF6AC0F8};
    private static final int[] CONFETTI = {0xFFFFD45A, 0xFFE24A3C, 0xFF3F8FE0, 0xFF58B84C, 0xFFF08AC0};
    /** Places de l'équipe au Panthéon : décalage depuis le centre, puis hauteur des pieds. */
    private static final int[][] TEAM = {{-170, 186}, {-238, 252}, {-124, 276}, {170, 186}, {238, 252}, {124, 276}};

    private static ScenePayload scene, sign;
    /** Heure de début, 0 tant que la scène attend. */
    private static long sceneStart, sceneReceived, signStart, countStart;
    /** Dernier chiffre du compte à rebours. */
    private static String count = "";
    private static int lastFrame;

    private Scenes() {}

    static void play(ScenePayload payload) {
        if (payload.kind() == ScenePayload.SIGN) {
            sign = payload;
            signStart = 0;
            return;
        }
        if (payload.kind() == ScenePayload.COUNT) {
            count = payload.title().getString();
            countStart = Util.getMillis();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean fighting = CobblemonClient.INSTANCE.getBattle() != null;
        // En plein combat, une entrée de boss cacherait l'interface : la notification suffit.
        if (payload.kind() == ScenePayload.BOSS && fighting) return;
        if (payload.kind() == ScenePayload.VERSUS && mc.player != null && mc.screen instanceof AbstractContainerScreen<?>
                && payload.sides().stream().anyMatch(s -> s.name().equals(mc.player.getGameProfile().getName()))) {
            mc.player.closeContainer();
        }
        scene = payload;
        sceneStart = 0;
        sceneReceived = Util.getMillis();
        lastFrame = -1;
    }

    static void clear() {
        scene = null;
        sign = null;
    }

    /** Une scène occupe tout l'écran. */
    static boolean playing() {
        return scene != null && sceneStart != 0;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = Util.getMillis();
        if (scene != null && sceneStart == 0 && ready(now)) sceneStart = now;
        if (playing()) {
            float f = (now - sceneStart) * FPS / 1000f;
            if (f >= end(scene.kind())) scene = null;
            else if (!mc.options.hideGui) renderScene(g, mc, f);
            return;
        }
        float c = (now - countStart) * FPS / 1000f;
        if (c < COUNT_END && !mc.options.hideGui) renderCount(g, c);
        if (sign != null) {
            if (signStart == 0) signStart = now;
            float f = (now - signStart) * FPS / 1000f;
            if (f >= SIGN_END) sign = null;
            else if (!mc.options.hideGui) renderSign(g, mc.font, f);
        }
    }

    private static boolean ready(long now) {
        if (scene.kind() != ScenePayload.HALL || now - sceneReceived > MAX_WAIT_MS) return true;
        return CobblemonClient.INSTANCE.getBattle() == null && now - sceneReceived > 1500;
    }

    private static int end(int kind) {
        return kind == ScenePayload.VERSUS ? VERSUS_END : kind == ScenePayload.BOSS ? BOSS_END : HALL_END;
    }

    private static void renderScene(GuiGraphics g, Minecraft mc, float f) {
        int frame = (int) f;
        Stage st = new Stage(g);
        switch (scene.kind()) {
            case ScenePayload.VERSUS -> versus(st, mc, f, frame);
            case ScenePayload.BOSS -> boss(st, mc, f, frame);
            default -> hall(st, mc, f, frame);
        }
        st.close();
        lastFrame = frame;
    }

    /** Vrai une seule fois, quand la scène dépasse cette image. */
    private static boolean cue(int at, int frame) {
        return lastFrame < at && frame >= at;
    }

    private static void sound(Minecraft mc, SoundEvent sound, float pitch, float volume) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static float ease(float t) {
        t = 1 - Mth.clamp(t, 0, 1);
        return 1 - t * t * t;
    }

    /** Comme {@link #ease}, en dépassant un peu l'arrivée. */
    static float overshoot(float t) {
        t = Mth.clamp(t, 0, 1) - 1;
        return 1 + 2.7f * t * t * t + 1.7f * t * t;
    }

    private static void shake(Stage st, int frame, int strength) {
        Random r = new Random(frame * 31L);
        st.view(r.nextInt(2 * strength + 1) - strength, r.nextInt(2 * strength + 1) - strength, -Stage.EDGE, Stage.H + Stage.EDGE);
    }

    // ---------------------------------------------------------------- duel

    private static void versus(Stage st, Minecraft mc, float f, int frame) {
        List<Side> sides = scene.sides();
        // Un ou deux joueurs par camp : le premier camp d'abord.
        int per = sides.size() / 2;
        if (per == 0) return;
        if (frame < 8) {
            if (frame % 4 < 2) st.flash(.85f, 0xFFFFFF);
            return;
        }
        if (frame >= 28 && frame < 36) shake(st, frame, 5);
        if (cue(28, frame)) sound(mc, SoundEvents.ANVIL_LAND, .6f, .6f);
        if (cue(VERSUS_END - 18, frame)) sound(mc, SoundEvents.IRON_DOOR_CLOSE, .7f, .8f);

        // Deux pans de couleur séparés par un éclair.
        float open = ease((f - 8) / 8);
        int off = Math.round((1 - open) * (st.w / 2f + 100));
        Random r = new Random(frame / 2);
        float[] x = new float[9];
        for (int i = 0; i < 9; i++) {
            x[i] = st.cx + 50 - 100 * i / 8f + (i > 0 && i < 8 ? (r.nextInt(11) - 5) * (i % 2 == 0 ? -1 : 2) : 0);
        }
        for (int side = -1; side <= 1; side += 2) {
            float edge = side < 0 ? -Stage.EDGE : st.w + Stage.EDGE;
            for (int i = 0; i < 8; i++) {
                int y0 = i == 0 ? -Stage.EDGE : i * 45, y1 = i == 7 ? Stage.H + Stage.EDGE : i * 45 + 45;
                st.quad(edge, y0, edge, y1, x[i + 1] + side * off, y1, x[i] + side * off, y0, side < 0 ? 0xFFA82A34 : 0xFF2A4AA8);
            }
            streaks(st, x, side, off, f);
        }

        float in = ease((f - 14) / 9);
        int k = per == 1 ? 11 : 8;
        for (int i = 0; i < 2 * per; i++) {
            int s = i / per, dir = s == 0 ? -1 : 1;
            PlayerSkin skin = FairGui.skin(sides.get(i).name());
            float from = (per == 1 ? 23 : 8 + i % per * 18 * k) + (f - 20) * .18f;
            int px = Math.round((s == 0 ? from : st.w - from - 16 * k) + dir * (1 - in) * 380);
            st.bodyShadow(skin, px - dir * k, 47 + (11 - k) * 24 + 8, k);
            st.body(skin, px, 47 + (11 - k) * 24, k, 3);
        }
        if (open >= 1) {
            int[] colors = {FairGui.INK, GOLD_LINE, WHITE};
            float[] widths = {7, 4, 1.5f};
            for (int c = 0; c < 3; c++) {
                for (int i = 0; i < 8; i++) {
                    float y0 = i == 0 ? -Stage.EDGE : i * 45, y1 = i == 7 ? Stage.H + Stage.EDGE : i * 45 + 45, b = widths[c];
                    st.quad(x[i] - b, y0, x[i + 1] - b, y1, x[i + 1] + b, y1, x[i] + b, y0, colors[c]);
                }
            }
        }

        float names = ease((f - 32) / 7);
        for (int s = 0; s < 2 && names > 0; s++) {
            List<Side> camp = sides.subList(s * per, (s + 1) * per);
            String who = String.join(" & ", camp.stream().map(Side::name).toList());
            int bw = 250, bx = Math.round(s == 0 ? -bw + bw * names : st.w - bw * names);
            band(st, bx - (s == 0 ? Stage.EDGE : 0), 300, bw + Stage.EDGE, 46, GOLD_LINE);
            // Seul, on voit aussi les Balls de son équipe.
            float scale = Math.min(3, (per == 1 ? 118f : 226f) / Math.max(1, st.font.width(who)));
            int nw = st.wordWidth(who, scale);
            st.word(who, s == 0 ? bx + 12 : bx + bw - 12 - nw, 323 - 4 * scale, scale, WHITE, 0xFFD8DCF0);
            for (int i = 0; per == 1 && i < Math.min(6, camp.get(0).team()); i++) {
                int age = frame - 38 - i * 2;
                if (age <= 0) continue;
                FairGui.sprite(st.g, Sprite.BALL, (s == 0 ? bx + 138 : bx + 6) + i * 18, 314 - (age < 3 ? 5 : 0));
            }
        }
        if (frame >= 24) {
            float scale = 9 * Math.max(1, 2.6f - .4f * (f - 24));
            st.word("VS", st.cx - st.wordWidth("VS", scale) / 2f, 165 - 3.5f * scale, scale, GOLD_LIGHT, 0xFFFF8A3A);
            if (frame >= 28 && frame < 31) st.flash(1 - .35f * (f - 28), 0xFFFFFF);
        }

        // Une Poké Ball se referme sur le combat.
        float close = ease((f - VERSUS_END + 22) / 12);
        if (f > VERSUS_END - 22) {
            int half = Math.round(180 * close), wide = st.w + 2 * Stage.EDGE;
            st.rect(-Stage.EDGE, -Stage.EDGE, wide, half + Stage.EDGE, 0xFFD8382C);
            st.rect(-Stage.EDGE, half - 10, wide, 10, FairGui.INK);
            st.rect(-Stage.EDGE, Stage.H - half, wide, half + Stage.EDGE, 0xFFF2EEE4);
            st.rect(-Stage.EDGE, Stage.H - half, wide, 10, FairGui.INK);
            if (close > .98f) {
                disc(st, 52, FairGui.INK);
                disc(st, 36, 0xFFF2EEE4);
                disc(st, 22, FairGui.INK);
                disc(st, 18, WHITE);
            }
            st.flash((f - VERSUS_END + 7) / 5, 0);
        }
    }

    /** Traits de vitesse, coupés à l'éclair. */
    private static void streaks(Stage st, float[] edge, int side, int off, float f) {
        Random r = new Random(side < 0 ? 3 : 5);
        int[] colors = side < 0 ? REDS : BLUES;
        for (int i = 0; i < 46; i++) {
            int y = r.nextInt(Stage.H / 4) * 4, len = 60 + r.nextInt(200), h = 2 + 2 * r.nextInt(3);
            float speed = 14 + r.nextInt(20), at = Mth.positiveModulo(r.nextInt(900) - side * speed * f, st.w + 260f) - 260;
            int seg = y / 45;
            int limit = Math.round(Mth.lerp((y - seg * 45) / 45f, edge[seg], edge[Math.min(8, seg + 1)])) + side * off;
            int x0 = Math.round(at), x1 = x0 + len;
            if (side < 0) x1 = Math.min(x1, limit);
            else x0 = Math.max(x0, limit);
            if (x1 > x0) st.rect(x0, y, x1 - x0, h, colors[i % 3]);
        }
    }

    private static void band(Stage st, int x, int y, int w, int h, int line) {
        st.rect(x, y, w, h, FairGui.INK);
        st.rect(x, y + 2, w, 2, line);
        st.rect(x, y + h - 4, w, 2, line);
    }

    /** Disque au centre de l'écran, en lignes de deux pixels. */
    private static void disc(Stage st, int radius, int color) {
        for (int y = -radius; y < radius; y += 2) {
            int half = (int) Math.sqrt(radius * radius - (y + 1) * (y + 1)) / 2 * 2;
            st.rect(st.cx - half, 180 + y, 2 * half, 2, color);
        }
    }

    // ---------------------------------------------------------------- entrée d'un boss

    private static void boss(Stage st, Minecraft mc, float f, int frame) {
        if (scene.mons().isEmpty()) return;
        Mon mon = scene.mons().get(0);
        if (cue(14, frame)) sound(mc, SoundEvents.WARDEN_HEARTBEAT, .8f, 1);
        if (cue(29, frame)) sound(mc, SoundEvents.WARDEN_HEARTBEAT, 1, 1);
        if (cue(44, frame)) {
            sound(mc, SoundEvents.GENERIC_EXPLODE.value(), .8f, .7f);
            ResourceLocation cry = ResourceLocation.fromNamespaceAndPath("cobblemon", "pokemon." + mon.species().getPath() + ".cry");
            if (mc.getSoundManager().getSoundEvent(cry) != null) sound(mc, SoundEvent.createVariableRangeEvent(cry), 1, 1);
        }
        if (frame < 14) {
            // L'écran tremble et se ferme.
            shake(st, frame, 4);
            st.flash(f / 18, 0x0C0618);
            curtains(st, Math.round(180 * ease(f / 13)));
            return;
        }
        if (frame < 84) {
            if (frame > 34 && frame < 48 || frame >= 56 && frame < 59) shake(st, frame, frame < 44 ? 3 : 6);
            bossImage(st, mon, f);
            return;
        }
        // L'image se coupe en deux et rend l'écran au jeu.
        float q = (f - 84) / 12;
        int d = Math.round(190 * q * q);
        st.view(0, -d, 0, 180);
        bossImage(st, mon, f);
        st.rect(0, 178, st.w, 2, WHITE);
        st.view(0, d, 180, Stage.H);
        bossImage(st, mon, f);
        st.rect(0, 180, st.w, 2, WHITE);
    }

    private static void bossImage(Stage st, Mon mon, float f) {
        PokeArt art = PokeArt.of(mon);
        float k = Math.min(3, 250f / art.h);
        int half = Math.round(art.h * k / 2);
        st.g.pose().pushPose();
        if (f < 44) {
            rays(st, f, 0xFF140A22, 0xFF24123C);
            int rise = Math.round((1 - ease((f - 14) / 22)) * 90);
            art.silhouette(st, st.cx, 180 + half + rise, k, 0xFF0A0610, f % 10 < 5 ? 3 : 0, 0xFFB060E0);
            curtains(st, Math.round(180 - 140 * ease((f - 14) / 8)));
        } else {
            float a = f - 44;
            rays(st, f * 2, 0xFF5A2A8A, 0xFF8A48C8);
            art.draw(st, st.cx, 170 + half + (int) (4 * Math.sin(a / 5)), k, 3, FairGui.INK);
            curtains(st, 40);
            if (a > 6) {
                String name = mon.name().getString().toUpperCase(), level = I18n.get("scene.cobblemonmanhunt.level", mon.level());
                float scale = Math.min(6, (st.w - 140f) / st.font.width(name));
                int nw = st.wordWidth(name, scale);
                float x = -nw + (st.cx + nw / 2f) * ease((a - 6) / 6) + (a - 12) * .4f;
                band(st, -Stage.EDGE, 250, st.w + 2 * Stage.EDGE, 62, 0xFFB060E0);
                st.word(name, x, 281 - 3.5f * scale, scale, 0xFFF0D0FF, 0xFFA850E0);
                if (a > 14) st.word(level, x + nw + 14, 281 + 3.5f * scale - 14, 2, GOLD_LIGHT, GOLD);
            }
            st.flash(1 - a / 6, 0xFFFFFF);
        }
        st.g.pose().popPose();
    }

    private static void curtains(Stage st, int h) {
        st.rect(-Stage.EDGE, -Stage.EDGE, st.w + 2 * Stage.EDGE, h + Stage.EDGE, FairGui.INK);
        st.rect(-Stage.EDGE, Stage.H - h, st.w + 2 * Stage.EDGE, h + Stage.EDGE, FairGui.INK);
    }

    private static void rays(Stage st, float f, int back, int color) {
        st.rect(-Stage.EDGE, -Stage.EDGE, st.w + 2 * Stage.EDGE, Stage.H + 2 * Stage.EDGE, back);
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI / 7 + f * .03;
            float x1 = st.cx + (float) (st.w * Math.cos(a)), y1 = 170 + (float) (st.w * Math.sin(a));
            float x2 = st.cx + (float) (st.w * Math.cos(a + .22)), y2 = 170 + (float) (st.w * Math.sin(a + .22));
            st.quad(st.cx, 170, x1, y1, x2, y2, x2, y2, color);
        }
    }

    // ---------------------------------------------------------------- Panthéon

    private static void hall(Stage st, Minecraft mc, float f, int frame) {
        if (scene.sides().isEmpty()) return;
        float out = (f - HALL_END + 8) / 8;
        int[] sky = {0xFF0E1430, 0xFF131B3E, 0xFF19244E, 0xFF202E60, 0xFF283A74};
        for (int i = 0; i < 5; i++) st.rect(0, i * 52, st.w, 52, sky[i]);
        st.rect(0, 260, st.w, 100, 0xFF2F2350);
        st.rect(0, 260, st.w, 3, 0xFF5A46A0);
        // Projecteurs qui balaient la scène.
        int sway = (int) (20 * Math.sin(f / 14));
        for (int from : new int[]{st.cx - 260, st.cx, st.cx + 260}) {
            st.quad(from, 0, st.cx - 60 + sway, 284, st.cx + 60 + sway, 284, from, 0, 0x22FFF0BE);
        }
        for (int y = -16; y < 16; y += 2) {
            int half = (int) (95 * Math.sqrt(1 - (y + 1) * (y + 1) / 256.0));
            st.rect(st.cx - half, 284 + y, 2 * half, 2, 0x5AFFF0BE);
        }

        List<Mon> team = scene.mons();
        for (int i = 0; i < Math.min(6, team.size()); i++) {
            float t = f - 34 - i * 7;
            if (t < 0) continue;
            if (cue(34 + i * 7, frame)) sound(mc, SoundEvents.NOTE_BLOCK_CHIME.value(), .8f + i * .12f, 1);
            int x = st.cx + TEAM[i][0], y = TEAM[i][1];
            for (int row = -6; row < 6; row += 2) {
                int half = (int) (34 * Math.sqrt(1 - (row + 1) * (row + 1) / 36.0));
                st.rect(x - half, y + row, 2 * half, 2, 0xFF1C1638);
            }
            PokeArt art = PokeArt.of(team.get(i));
            if (t < 6) art.silhouette(st, x, y + 2, overshoot(t / 6), WHITE, 0, 0);
            else art.draw(st, x, y + 2, 1, 1, FairGui.INK);
        }
        if (frame >= 6) {
            int drop = Math.round((1 - overshoot((f - 6) / 10)) * 260);
            // Deux gagnants à l'image au plus : au-delà, ils cacheraient les Pokémon.
            int shown = Math.min(2, scene.winners());
            for (int i = 0; i < shown; i++) {
                int x = st.cx - 48 + (2 * i - shown + 1) * 48;
                st.body(FairGui.skin(scene.sides().get(i).name()), x, 92 - drop, 6, 2);
            }
        }
        if (cue(18, frame)) sound(mc, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, .8f);
        if (frame >= 18) {
            String title = scene.title().getString();
            float scale = Math.min(4, (st.w - 40f) / st.font.width(title));
            st.word(title, st.cx - st.wordWidth(title, scale) / 2f, -40 + 66 * ease((f - 18) / 8), scale, GOLD_LIGHT, GOLD);
            confetti(st, f, frame);
        }
        if (frame >= 82) scores(st, Math.round(Stage.H + 4 - 48 * ease((f - 82) / 8)));
        st.flash(Math.max(1 - f / 8, out), 0);
    }

    private static void confetti(Stage st, float f, int frame) {
        Random r = new Random(4);
        for (int i = 0; i < 90; i++) {
            int x = r.nextInt(st.w), y = r.nextInt(400) - 400;
            float speed = 1.6f + r.nextFloat() * 1.8f;
            int yy = (int) (y + speed * (f - 18) * 3);
            if (yy < 0 || yy >= Stage.H) continue;
            st.rect((int) (x + 6 * Math.sin(f / 6 + x)), yy, 3, (frame / 4 + x) % 2 == 0 ? 1 : 3, CONFETTI[i % CONFETTI.length]);
        }
    }

    /** Une ligne par écran : tête, nom, légendaires, Pokémon volés et duels gagnés de deux à quatre joueurs. */
    private static void scores(Stage st, int y) {
        List<Side> sides = scene.sides().subList(0, Math.min(4, scene.sides().size()));
        st.rect(0, y, st.w, Stage.H - y, FairGui.INK);
        int cell = Math.min(230, (st.w - 20) / sides.size()), left = st.cx - cell * sides.size() / 2;
        boolean names = cell > 170;
        for (int i = 0; i < sides.size(); i++) {
            Side s = sides.get(i);
            int x = left + i * cell + 8, color = i < scene.winners() ? FairGui.YELLOW : FairGui.CREAM;
            FairGui.face(st.g, s.name(), x, y + 13, 2);
            x += 24;
            if (names) {
                String name = st.font.plainSubstrByWidth(s.name(), cell - 150);
                st.g.drawString(st.font, name, x, y + 18, color, false);
                x += cell - 146;
            }
            FairGui.sprite(st.g, Sprite.STAR, x, y + 17);
            st.g.drawString(st.font, String.valueOf(s.legends()), x + 12, y + 18, color, false);
            FairGui.sprite(st.g, Sprite.SMALL_BALL, x + 37, y + 17);
            st.g.drawString(st.font, String.valueOf(s.stolen()), x + 48, y + 18, color, false);
            st.g.renderItem(new ItemStack(Items.IRON_SWORD), x + 66, y + 14);
            st.g.drawString(st.font, String.valueOf(s.duelsWon()), x + 85, y + 18, color, false);
        }
    }

    // ---------------------------------------------------------------- compte à rebours

    /** Le chiffre arrive trop grand et se pose en haut de l'écran, au-dessus du viseur. */
    private static void renderCount(GuiGraphics g, float f) {
        Stage st = new Stage(g);
        float scale = 14 - 5 * ease(f / 5);
        st.word(count, st.cx - st.wordWidth(count, scale) / 2f, 96 - 3.5f * scale, scale, GOLD_LIGHT, GOLD);
        st.close();
    }

    // ---------------------------------------------------------------- enseigne

    private static void renderSign(GuiGraphics g, Font font, float f) {
        String title = sign.title().getString(), sub = sign.subtitle().getString();
        int scale = font.width(title) * 2 + 30 > g.guiWidth() - 40 ? 1 : 2;
        int w = Math.min(g.guiWidth() - 20, Math.max(font.width(title) * scale, font.width(sub)) + 28);
        int h = sub.isEmpty() ? 30 : 42, x = (g.guiWidth() - w) / 2, rest = g.guiHeight() * 27 / 100;
        float up = Mth.clamp((f - SIGN_END + 8) / 8, 0, 1);
        int y = Math.round(rest - (rest + h + 10) * (1 - overshoot(f / 12) + up * up));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        FairGui.chain(g, x + 12, 0, y);
        FairGui.chain(g, x + w - 15, 0, y);
        FairGui.shadow(g, x, y, w, h);
        FairGui.board(g, x, y, w, h, true);
        int tx = (g.guiWidth() - font.width(title) * scale) / 2;
        g.pose().pushPose();
        g.pose().translate(tx, y + 8, 0);
        g.pose().scale(scale, scale, 1);
        Integer color = sign.title().getStyle().getColor() == null ? null : sign.title().getStyle().getColor().getValue();
        FairGui.text(g, font, title, 0, 0, color == null ? GOLD : 0xFF000000 | color);
        g.pose().popPose();
        if (!sub.isEmpty()) FairGui.centered(g, font, sub, g.guiWidth() / 2, y + 28, FairGui.CREAM);
        FairGui.sprite(g, Sprite.MASCOT, x - 11, y - 12);
        g.pose().popPose();
    }
}
