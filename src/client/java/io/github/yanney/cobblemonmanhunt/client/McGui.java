package io.github.yanney.cobblemonmanhunt.client;

import net.minecraft.client.gui.GuiGraphics;

/** Dessin « à la Minecraft » : panneaux biseautés, cases d'inventaire, et une Poké Ball. */
public final class McGui {
    public static final int TEXT = 0xFF404040;
    public static final int PANEL = 0xFFC6C6C6;
    public static final int LIGHT = 0xFFFFFFFF;
    public static final int SHADOW = 0xFF555555;
    public static final int OUTLINE = 0xFF000000;
    public static final int SLOT = 0xFF8B8B8B;
    public static final int SLOT_DARK = 0xFF373737;
    public static final int POKE_RED = 0xFFE3350D;
    public static final int POKE_RED_DARK = 0xFF9E1E05;
    public static final int GOLD = 0xFFFFC83D;
    /** Fond des cadres « Mise » et « Cible ». */
    public static final int PANEL_DARK = 0xFFA9A9A9;

    private McGui() {}

    /** Panneau gris d'un coffre/four : contour noir arrondi, reflet blanc en haut à gauche, ombre en bas à droite. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 2, y, x + w - 2, y + 1, OUTLINE);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, OUTLINE);
        g.fill(x, y + 2, x + 1, y + h - 2, OUTLINE);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, OUTLINE);
        g.fill(x + 1, y + 1, x + 2, y + 2, OUTLINE);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, OUTLINE);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, OUTLINE);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, OUTLINE);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, PANEL);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, PANEL);
        g.fill(x + 2, y + 1, x + w - 3, y + 3, LIGHT);
        g.fill(x + 1, y + 2, x + 3, y + h - 3, LIGHT);
        g.fill(x + 3, y + h - 3, x + w - 2, y + h - 1, SHADOW);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 2, SHADOW);
    }

    /** Creux biseauté (inverse du panneau), pour encadrer une zone. */
    public static void inset(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w - 1, y + 1, SLOT_DARK);
        g.fill(x, y, x + 1, y + h - 1, SLOT_DARK);
        g.fill(x + 1, y + h - 1, x + w, y + h, LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h, LIGHT);
    }

    /** Case d'inventaire 18×18 ; l'objet se dessine en (x+1, y+1). */
    public static void slot(GuiGraphics g, int x, int y) {
        inset(g, x, y, 18, 18, SLOT);
    }

    /** Case sélectionnée : liseré doré autour de la case. */
    public static void selectedSlot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 19, y + 19, GOLD);
        slot(g, x, y);
    }

    /** Poké Ball pixelisée de rayon r centrée en (cx, cy). */
    public static void pokeball(GuiGraphics g, int cx, int cy, int r) {
        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                int d2 = dx * dx + dy * dy;
                if (d2 > r * r) continue;
                int color;
                if (d2 > (r - 1) * (r - 1)) color = OUTLINE;
                else if (Math.abs(dy) <= 1) color = OUTLINE;
                else if (dy < 0) color = (dx < -r / 3 && dy < -r / 3) ? 0xFFFF6A4A : POKE_RED;
                else color = 0xFFF0F0F0;
                g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
            }
        }
        int b = Math.max(2, r / 3);
        g.fill(cx - b - 1, cy - b - 1, cx + b + 2, cy + b + 2, OUTLINE);
        g.fill(cx - b, cy - b, cx + b + 1, cy + b + 1, 0xFFF0F0F0);
        g.fill(cx - b / 2, cy - b / 2, cx + b / 2 + 1, cy + b / 2 + 1, 0xFFBDBDBD);
    }

    /** Bandeau de titre façon Poké Ball : rouge, liseré noir, petit bouton blanc à gauche. */
    public static void pokeHeader(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 12, POKE_RED);
        g.fill(x, y, x + w, y + 1, 0xFFFF6A4A);
        g.fill(x, y + 10, x + w, y + 12, POKE_RED_DARK);
        g.fill(x, y + 12, x + w, y + 13, OUTLINE);
        pokeball(g, x + 7, y + 6, 4);
    }

    /** Petite flèche pixel vers la droite (8×9), centrée verticalement sur y. */
    public static void arrow(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 5; i++) {
            g.fill(x + i, y - 4 + i, x + i + 4, y - 3 + i, SHADOW);
            g.fill(x + i, y + 4 - i, x + i + 4, y + 5 - i, SHADOW);
        }
    }

    /** Bouton en relief (curseur de la barre de défilement, comme le créatif). */
    public static void button(GuiGraphics g, int x, int y, int w, int h, boolean active) {
        g.fill(x, y, x + w, y + h, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, active ? PANEL : SLOT);
        g.fill(x + 1, y + 1, x + w - 2, y + 2, LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 2, LIGHT);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, SHADOW);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, SHADOW);
    }
}
