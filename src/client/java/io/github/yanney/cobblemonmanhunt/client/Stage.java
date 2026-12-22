package io.github.yanney.cobblemonmanhunt.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import org.joml.Matrix4f;

/**
 * Toile des scènes plein écran : toujours 360 pixels de haut, quelle que soit l'échelle d'interface, pour que les pixels
 * restent carrés et de même taille. Les coordonnées de toutes les méthodes sont celles de la toile.
 */
final class Stage {
    static final int H = 360;
    /** Marge dessinée hors de l'écran, pour que les secousses ne découvrent pas le jeu. */
    static final int EDGE = 12;
    /** Devant toute l'interface de Minecraft. */
    private static final int Z = 5000;

    final GuiGraphics g;
    final Font font;
    final int w, cx;
    private final float pixels;
    private final int windowHeight;
    private int dx, dy, top, bottom = H;

    Stage(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        this.g = g;
        font = mc.font;
        windowHeight = window.getHeight();
        pixels = windowHeight / (float) H;
        w = (int) Math.ceil(window.getWidth() / pixels);
        cx = w / 2;
        float scale = (float) (pixels / window.getGuiScale());
        g.pose().pushPose();
        g.pose().translate(0, 0, Z);
        g.pose().scale(scale, scale, 1);
    }

    void close() {
        g.flush();
        RenderSystem.disableScissor();
        g.pose().popPose();
    }

    /** Décale tout ce qui suit et ne garde que les lignes {@code from} à {@code to} de la toile. */
    void view(int moveX, int moveY, int from, int to) {
        g.pose().translate(moveX - dx, moveY - dy, 0);
        dx = moveX;
        dy = moveY;
        top = from;
        bottom = to;
        scissor(from, to);
    }

    private void scissor(int from, int to) {
        g.flush();
        int y0 = Math.round((Math.max(from, top) + dy) * pixels), y1 = Math.round((Math.min(to, bottom) + dy) * pixels);
        RenderSystem.enableScissor(0, windowHeight - y1, Minecraft.getInstance().getWindow().getWidth(), Math.max(0, y1 - y0));
    }

    void rect(int x, int y, int width, int height, int color) {
        g.fill(x, y, x + width, y + height, color);
    }

    /** Remplit tout l'écran. */
    void flash(float alpha, int rgb) {
        int a = Math.round(255 * Math.min(1, alpha));
        if (a > 0) rect(-EDGE, -EDGE, w + 2 * EDGE, H + 2 * EDGE, a << 24 | rgb);
    }

    /** Quadrilatère plein, sommets dans l'ordre du contour. */
    void quad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int color) {
        float area = (x2 - x1) * (y3 - y1) - (x3 - x1) * (y2 - y1) + (x3 - x1) * (y4 - y1) - (x4 - x1) * (y3 - y1);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer out = g.bufferSource().getBuffer(RenderType.gui());
        // La carte graphique ignore les faces vues de dos : on impose le même sens de rotation que Minecraft.
        out.addVertex(m, x1, y1, 0).setColor(color);
        if (area > 0) out.addVertex(m, x4, y4, 0).setColor(color);
        else out.addVertex(m, x2, y2, 0).setColor(color);
        out.addVertex(m, x3, y3, 0).setColor(color);
        if (area > 0) out.addVertex(m, x2, y2, 0).setColor(color);
        else out.addVertex(m, x4, y4, 0).setColor(color);
        g.flush();
        // La profondeur d'une forme penchée est imprécise : la suite passe franchement devant.
        g.pose().translate(0, 0, 2);
    }

    int wordWidth(String s, float scale) {
        return Math.round((font.width(s) - 1) * scale);
    }

    /** Mot géant en deux tons, cerné d'encre ; {@code x, y} est le coin haut gauche des lettres. */
    void word(String s, float x, float y, float scale, int light, int dark) {
        float border = Math.min(3, scale);
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) if (i != 0 || j != 0) print(s, x + i * border, y + j * border, scale, FairGui.INK);
        }
        print(s, x, y, scale, dark);
        scissor(top, Math.round(y + 3.5f * scale));
        print(s, x, y, scale, light);
        scissor(top, bottom);
    }

    private void print(String s, float x, float y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Joueur de face, en pied : 16 pixels de large et 32 de haut, fois {@code k}, avec un contour. */
    void body(PlayerSkin skin, int x, int y, int k, int border) {
        g.setColor(.03f, .02f, .02f, 1);
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) if (i != 0 || j != 0) skin(skin, x + i * border, y + j * border, k);
        }
        g.setColor(1, 1, 1, 1);
        skin(skin, x, y, k);
    }

    void bodyShadow(PlayerSkin skin, int x, int y, int k) {
        RenderSystem.enableBlend();
        g.setColor(0, 0, 0, .35f);
        // Sans la seconde couche, qui assombrirait deux fois l'ombre.
        layer(skin, x, y, k, false);
        g.setColor(1, 1, 1, 1);
    }

    private void skin(PlayerSkin skin, int x, int y, int k) {
        layer(skin, x, y, k, false);
        layer(skin, x, y, k, true);
    }

    private void layer(PlayerSkin skin, int x, int y, int k, boolean over) {
        int arm = skin.model() == PlayerSkin.Model.SLIM ? 3 : 4;
        part(skin, x, y, k, 4, 0, over ? 40 : 8, 8, 8, 8);
        part(skin, x, y, k, 4, 8, 20, over ? 36 : 20, 8, 12);
        part(skin, x, y, k, 4 - arm, 8, 44, over ? 36 : 20, arm, 12);
        part(skin, x, y, k, 12, 8, over ? 52 : 36, 52, arm, 12);
        part(skin, x, y, k, 4, 20, 4, over ? 36 : 20, 4, 12);
        part(skin, x, y, k, 8, 20, over ? 4 : 20, 52, 4, 12);
    }

    private void part(PlayerSkin skin, int x, int y, int k, int px, int py, int u, int v, int pw, int ph) {
        g.blit(skin.texture(), x + px * k, y + py * k, pw * k, ph * k, u, v, pw, ph, 64, 64);
    }
}
