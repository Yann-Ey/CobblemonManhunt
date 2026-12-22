package io.github.yanney.cobblemonmanhunt.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Boutons du stand : toile colorée (lancer), planche de bois (actions), étiquette de papier (catégories). */
class FairButton extends Button {
    enum Look { CLOTH, WOOD, TAB }

    private final Look look;
    private boolean selected;

    FairButton(int x, int y, int w, int h, Component message, OnPress onPress, Look look) {
        super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
        this.look = look;
    }

    void setSelected(boolean selected) {
        this.selected = selected;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX(), y = getY(), w = width, h = height;
        boolean hover = isHoveredOrFocused();
        int down = isHovered() && Minecraft.getInstance().mouseHandler.isLeftPressed() ? 1 : 0;
        var font = Minecraft.getInstance().font;
        String label = font.plainSubstrByWidth(getMessage().getString(), w - 6);
        int cx = x + w / 2, ty = y + (h - 8) / 2;
        switch (look) {
            case CLOTH -> {
                int c = FairGui.shade(FairGui.CLOTH, hover ? 1.2f : 1f);
                g.fill(x, y + 1, x + w, y + h - 1, FairGui.INK);
                g.fill(x + 1, y, x + w - 1, y + h, FairGui.INK);
                g.fill(x + 2, y + 2, x + w - 2, y + h - 2, c);
                g.fill(x + 2, y + 2, x + w - 2, y + 4, FairGui.shade(c, 1.25f));
                if (down == 0) g.fill(x + 2, y + h - 5, x + w - 2, y + h - 2, FairGui.shade(c, .68f));
                FairGui.sprite(g, FairGui.Sprite.BALL, x + 5, y + (h - 19) / 2 + down);
                FairGui.centered(g, font, label, cx + 9, ty - 1 + down, FairGui.CREAM);
            }
            case WOOD -> {
                FairGui.board(g, x, y, w, h, false);
                FairGui.centered(g, font, label, cx, ty + down, hover ? FairGui.YELLOW : FairGui.CREAM);
            }
            case TAB -> {
                if (selected) {
                    FairGui.paper(g, x, y, w, h, FairGui.PAPER, FairGui.PAPER_DARK);
                    g.drawString(font, label, cx - font.width(label) / 2, ty, FairGui.PAPER_VALUE, false);
                } else {
                    FairGui.board(g, x, y, w, h, true);
                    FairGui.centered(g, font, label, cx, ty, hover ? FairGui.YELLOW : FairGui.CREAM);
                }
            }
        }
    }
}
