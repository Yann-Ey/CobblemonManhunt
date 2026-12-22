package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.client.FairGui.Sprite;
import io.github.yanney.cobblemonmanhunt.network.OpenSetupPayload;
import io.github.yanney.cobblemonmanhunt.network.SetupOption;
import io.github.yanney.cobblemonmanhunt.network.StartGamePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Menu de début de partie : un stand de fête foraine. Enseigne et mascotte en haut, catégories sous le store, réglages sur
 * des fiches punaisées, joueurs et boutons sur le comptoir. Tout est envoyé au serveur (qui vérifie les droits et borne les
 * valeurs) au moment d'enregistrer ou de lancer.
 */
public class SetupScreen extends Screen {
    private static final String[] CATEGORIES = {"game", "hunt", "legends", "twists"};
    /** Réglage → interrupteur dont il dépend (grisé quand l'interrupteur est coupé). */
    private static final Map<String, String> DEPENDS = Map.of("traitor_chance", "traitor");
    private static final String SIGN = "Manhunt";
    private static final int[] PINS = {0xFFD8443A, 0xFF3F7FD8, 0xFF58A84C};
    private static final int CARD_H = 50, GAP = 8, SIGN_H = 32, COUNTER_H = 34, MAX_ROWS = 3;
    /** De l'enseigne aux premières fiches : enseigne, store, catégories. */
    private static final int ABOVE_CARDS = SIGN_H + 6 + 24 + 22;

    private final OpenSetupPayload info;
    private final Map<String, SetupOption> options = new LinkedHashMap<>();
    private final Map<String, Integer> initial = new LinkedHashMap<>();
    private final List<FairButton> tabs = new ArrayList<>();
    private String category = "game";
    private int scroll;
    private int age;

    // Disposition (calculée dans init)
    private int x, y, w, h;
    private int cardsX, cardsY, cardW, cols, visibleRows;
    private int buttonsLeft;

    public SetupScreen(OpenSetupPayload info) {
        super(Component.translatable("setup.cobblemonmanhunt.title"));
        this.info = info;
        for (SetupOption o : info.options()) {
            options.put(o.key(), o);
            initial.put(o.key(), o.value());
        }
    }

    @Override
    protected void init() {
        tabs.clear();
        w = Math.min(378, width - 14) / 36 * 36 + 18;
        if (w > width - 4) w -= 36;
        cols = w >= 330 ? 3 : 2;
        visibleRows = Mth.clamp((height - 6 - ABOVE_CARDS - COUNTER_H - 6 + GAP) / (CARD_H + GAP), 1, MAX_ROWS);
        h = ABOVE_CARDS + visibleRows * (CARD_H + GAP) + COUNTER_H;
        x = (width - w) / 2;
        y = Math.max(2, (height - h) / 2);
        cardsX = x + 24;
        cardsY = y + ABOVE_CARDS;
        cardW = (w - 48 - (cols - 1) * GAP) / cols;

        int tabW = (w - 48 - 3 * 4) / 4;
        for (int i = 0; i < CATEGORIES.length; i++) {
            String id = CATEGORIES[i];
            FairButton b = new FairButton(cardsX + i * (tabW + 4), y + SIGN_H + 32, tabW, 15,
                    Component.translatable("setup.cobblemonmanhunt.cat." + id), btn -> selectCategory(id), FairButton.Look.TAB);
            b.setSelected(id.equals(category));
            tabs.add(addRenderableWidget(b));
        }

        int by = counterY() + 5;
        int right = x + w - 8;
        int startW = w >= 330 ? 104 : 84;
        addRenderableWidget(new FairButton(right - startW, by, startW, 25, Component.translatable(info.running()
                ? "setup.cobblemonmanhunt.restart" : "setup.cobblemonmanhunt.start"),
                b -> send(StartGamePayload.START), FairButton.Look.CLOTH));
        buttonsLeft = right - startW;
        woodButton("setup.cobblemonmanhunt.save", by, StartGamePayload.SAVE);
        if (info.running()) woodButton("setup.cobblemonmanhunt.stop_short", by, StartGamePayload.STOP);
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    /** Petit bouton en bois, posé à gauche du précédent. */
    private void woodButton(String key, int by, int action) {
        Component text = Component.translatable(key);
        int bw = font.width(text) + 12;
        buttonsLeft -= bw + 4;
        addRenderableWidget(new FairButton(buttonsLeft, by + 4, bw, 17, text, b -> send(action), FairButton.Look.WOOD));
    }

    private int counterY() {
        return y + h - COUNTER_H;
    }

    private void selectCategory(String id) {
        category = id;
        scroll = 0;
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).setSelected(CATEGORIES[i].equals(id));
    }

    private void send(int action) {
        List<String> keys = new ArrayList<>();
        List<Integer> values = new ArrayList<>();
        for (SetupOption o : options.values()) {
            keys.add(o.key());
            values.add(o.value());
        }
        ClientPlayNetworking.send(new StartGamePayload(action, keys, values));
        onClose();
    }

    private List<SetupOption> visible() {
        List<SetupOption> list = new ArrayList<>();
        for (SetupOption o : options.values()) if (o.category().equals(category)) list.add(o);
        return list;
    }

    private int rows() {
        return (visible().size() + cols - 1) / cols;
    }

    private int maxScroll() {
        return Math.max(0, rows() - visibleRows);
    }

    private boolean enabled(SetupOption o) {
        String dep = DEPENDS.get(o.key());
        SetupOption d = dep == null ? null : options.get(dep);
        return d == null || d.value() != 0;
    }

    // ---------------------------------------------------------------- textes

    private Component valueText(SetupOption o) {
        int v = o.value();
        return switch (o.kind()) {
            case SetupOption.BOOL -> Component.translatable(v != 0 ? "setup.cobblemonmanhunt.on" : "setup.cobblemonmanhunt.off");
            case SetupOption.MINUTES -> Component.literal(v + " min");
            case SetupOption.PERCENT -> Component.literal(v + "%");
            case SetupOption.SECONDS -> Component.literal(v >= 60 && v % 60 == 0 ? (v / 60) + " min" : v + " s");
            case SetupOption.ONE_IN -> Component.translatable("setup.cobblemonmanhunt.one_in", v);
            case SetupOption.PLAYER -> Component.literal(v < info.players().size() ? info.players().get(v) : "?");
            default -> Component.literal(String.valueOf(v));
        };
    }

    private static Component label(SetupOption o) {
        return Component.translatable("setup.cobblemonmanhunt.opt." + o.key());
    }

    private static Component description(SetupOption o) {
        return Component.translatable("setup.cobblemonmanhunt.opt." + o.key() + ".desc");
    }

    private static ItemStack icon(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Item item = rl == null ? Items.BARRIER : BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.PAPER);
        return new ItemStack(item);
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        drawStand(g);
        drawSign(g, partialTick);
        List<SetupOption> list = visible();
        for (int i = 0; i < list.size(); i++) {
            int row = i / cols - scroll;
            if (row >= 0 && row < visibleRows) drawCard(g, list.get(i), i, mouseX, mouseY);
        }
        drawScrollBar(g);
        String hoveredPlayer = drawPlayers(g, mouseX, mouseY);
        for (var c : children()) if (c instanceof Renderable r) r.render(g, mouseX, mouseY, partialTick);
        SetupOption hovered = cardAt(mouseX, mouseY);
        if (hovered != null) FairGui.tooltip(g, font, label(hovered), description(hovered), mouseX, mouseY);
        else if (hoveredPlayer != null) FairGui.tooltip(g, font, Component.literal(hoveredPlayer), null, mouseX, mouseY);
    }

    /** Montants, panneau du fond, comptoir et store. */
    private void drawStand(GuiGraphics g) {
        int top = y + SIGN_H + 6, counter = counterY();
        FairGui.board(g, x + 5, top + 10, 14, counter - top - 8, true);
        FairGui.board(g, x + w - 19, top + 10, 14, counter - top - 8, true);
        FairGui.board(g, x + 14, top + 10, w - 28, counter - top - 8, false);
        FairGui.awning(g, x, top, w / 18);
        FairGui.shadow(g, x, counter, w, COUNTER_H);
        FairGui.board(g, x, counter, w, COUNTER_H, true);
        g.fill(x + 1, counter + 1, x + w - 1, counter + 3, 0xFF9A6C42);
    }

    /** Enseigne au bout de ses chaînes, qui tombe et rebondit à l'ouverture, et mascotte posée sur le store. */
    private void drawSign(GuiGraphics g, float partialTick) {
        float t = Math.min(1f, (age + partialTick) / 9f);
        int drop = Math.round(-30 * (1 - t) * Math.abs(Mth.cos(t * 7)));
        int sw = font.width(SIGN) * 2 + 24, sx = x + (w - sw) / 2, sy = y + drop;
        FairGui.chain(g, sx + 8, sy + SIGN_H - 1, 8 - drop);
        FairGui.chain(g, sx + sw - 11, sy + SIGN_H - 1, 8 - drop);
        FairGui.board(g, sx, sy, sw, SIGN_H, true);
        for (int i = 0; i < sw - 8; i += 8) {
            boolean lit = (i / 8 + age / 8) % 2 == 0;
            g.fill(sx + 4 + i, sy + 1, sx + 7 + i, sy + 4, FairGui.INK);
            g.fill(sx + 4 + i, sy + 1, sx + 6 + i, sy + 3, lit ? 0xFFFFE88A : 0xFFF0A030);
        }
        drawTitle(g, sx + 12, sy + 9);
        FairGui.sprite(g, Sprite.MASCOT, sx - 26, y + SIGN_H + 6 - 28);
        if (info.running()) {
            String left = ManhuntHud.clock(info.secondsLeft());
            FairGui.text(g, font, left, sx + sw + 8, y + SIGN_H - 6, FairGui.YELLOW);
        }
    }

    /** Titre en gros pixels, clair en haut et doré en bas. */
    private void drawTitle(GuiGraphics g, int tx, int ty) {
        int tw = font.width(SIGN) * 2;
        g.pose().pushPose();
        g.pose().translate(tx, ty, 0);
        g.pose().scale(2, 2, 1);
        FairGui.text(g, font, SIGN, 0, 0, 0xFFFFC83D);
        g.flush();
        g.enableScissor(tx, ty - 2, tx + tw, ty + 7);
        g.drawString(font, SIGN, 0, 0, 0xFFFFF3C4, false);
        g.disableScissor();
        g.pose().popPose();
    }

    private int cardX(int index) {
        return cardsX + index % cols * (cardW + GAP);
    }

    private int cardY(int index) {
        return cardsY + (index / cols - scroll) * (CARD_H + GAP) + index % cols % 2 * 2;
    }

    private void drawCard(GuiGraphics g, SetupOption o, int index, int mouseX, int mouseY) {
        int cx = cardX(index), cy = cardY(index), mid = cx + cardW / 2;
        boolean on = enabled(o);
        boolean changed = !initial.get(o.key()).equals(o.value());
        int color = !on ? FairGui.PAPER_OFF : index % 2 == 0 ? FairGui.PAPER : FairGui.PAPER_DARK;
        // Coin corné doré : réglage modifié depuis l'ouverture.
        FairGui.paper(g, cx, cy, cardW, CARD_H, color, changed ? 0xFFE4A62A : FairGui.shade(color, .7f));
        FairGui.pin(g, mid - 2, cy - 1, PINS[index % PINS.length]);
        FairGui.plain(g, font, font.split(label(o), cardW - 6).get(0), mid, cy + 5, FairGui.PAPER_INK);
        g.fill(mid - 9, cy + 14, mid + 9, cy + 32, FairGui.shade(color, .84f));
        g.renderItem(icon(o.icon()), mid - 8, cy + 15);
        boolean off = !on || o.kind() == SetupOption.BOOL && o.value() == 0;
        FairGui.plain(g, font, font.split(valueText(o), cardW - 28).get(0), mid, cy + 36, off ? 0xFF8A6A4A : FairGui.PAPER_VALUE);
        boolean bool = o.kind() == SetupOption.BOOL;
        drawArrow(g, cx + 4, cy + 34, -1, bool || o.value() > o.min(), mouseX, mouseY);
        drawArrow(g, cx + cardW - 13, cy + 34, 1, bool || o.value() < o.max(), mouseX, mouseY);
    }

    private void drawArrow(GuiGraphics g, int ax, int ay, int dir, boolean active, int mouseX, int mouseY) {
        boolean hover = active && mouseX >= ax - 2 && mouseX < ax + 11 && mouseY >= ay - 1 && mouseY < ay + 12;
        g.fill(ax, ay, ax + 9, ay + 11, FairGui.INK);
        int c = !active ? 0xFF8C7350 : hover ? 0xFFD8944E : 0xFFB07A48;
        g.fill(ax + 1, ay + 1, ax + 8, ay + 10, c);
        g.fill(ax + 1, ay + 1, ax + 8, ay + 2, FairGui.shade(c, 1.25f));
        g.fill(ax + 1, ay + 8, ax + 8, ay + 10, FairGui.shade(c, .7f));
        for (int k = 0; k < 3; k++) {
            int px = dir < 0 ? ax + 3 + k : ax + 5 - k;
            g.fill(px, ay + 5 - k, px + 1, ay + 6 + k, active ? FairGui.CREAM : 0xFFC4AE88);
        }
    }

    private void drawScrollBar(GuiGraphics g) {
        if (maxScroll() == 0) return;
        int track = visibleRows * (CARD_H + GAP) - GAP, bx = x + w - 23;
        int knob = track * visibleRows / rows();
        int ky = cardsY + (track - knob) * scroll / maxScroll();
        g.fill(bx, cardsY, bx + 3, cardsY + track, 0xFF3A2516);
        g.fill(bx, ky, bx + 3, ky + knob, FairGui.PAPER);
    }

    /** Têtes des joueurs sur le comptoir, avec le nom quand il y a la place. Renvoie le nom sous la souris. */
    private String drawPlayers(GuiGraphics g, int mouseX, int mouseY) {
        String hovered = null;
        int px = x + 9, py = counterY() + 9;
        for (String name : info.players()) {
            if (px + 18 > buttonsLeft - 4) break;
            FairGui.face(g, name, px, py, 2);
            if (mouseX >= px && mouseX < px + 18 && mouseY >= py && mouseY < py + 18) hovered = name;
            px += 22;
            int nameW = font.width(name);
            if (info.players().size() <= 2 && px + nameW + 6 < buttonsLeft - 4 - (info.players().size() - 1) * 22) {
                FairGui.text(g, font, name, px, py + 5, FairGui.CREAM);
                px += nameW + 8;
            }
        }
        return hovered;
    }

    // ---------------------------------------------------------------- souris

    private int indexAt(double mouseX, double mouseY) {
        int count = visible().size();
        for (int i = 0; i < count; i++) {
            int row = i / cols - scroll;
            if (row < 0 || row >= visibleRows) continue;
            int cx = cardX(i), cy = cardY(i);
            if (mouseX >= cx && mouseX < cx + cardW && mouseY >= cy && mouseY < cy + CARD_H) return i;
        }
        return -1;
    }

    private SetupOption cardAt(double mouseX, double mouseY) {
        int i = indexAt(mouseX, mouseY);
        return i < 0 ? null : visible().get(i);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int i = indexAt(mouseX, mouseY);
        if (i < 0 || button != 0) return super.mouseClicked(mouseX, mouseY, button);
        SetupOption o = visible().get(i);
        if (o.kind() == SetupOption.BOOL) {
            set(o, o.value() != 0 ? 0 : 1);
            return true;
        }
        int dir = mouseY < cardY(i) + 30 ? 0 : mouseX < cardX(i) + 18 ? -1 : mouseX >= cardX(i) + cardW - 18 ? 1 : 0;
        if (dir == 0) return true;
        int step = hasShiftDown() ? o.step() * 5 : o.step();
        int next = o.value() + dir * step;
        // Les pas « ronds » (5 en 5…) retombent sur un multiple du pas.
        if (step > 1 && o.min() % step == 0) next = Math.round(next / (float) step) * step;
        set(o, next);
        return true;
    }

    private void set(SetupOption o, int v) {
        SetupOption n = o.withValue(v);
        if (n.value() == o.value()) return;
        options.put(o.key(), n);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(),
                o.kind() == SetupOption.BOOL ? (n.value() != 0 ? 1.3f : 0.9f) : 1.1f, 0.5f));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll() == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
