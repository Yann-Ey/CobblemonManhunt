package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.network.OpenSetupPayload;
import io.github.yanney.cobblemonmanhunt.network.SetupOption;
import io.github.yanney.cobblemonmanhunt.network.StartGamePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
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
 * Menu de début de partie, façon menu d'hôte UHC : catégories à gauche, réglages en cartes cliquables
 * (interrupteurs et boutons − / +), résumé et « Lancer la partie » en bas. Tout est envoyé au serveur
 * (qui vérifie les droits et borne les valeurs) au moment d'enregistrer ou de lancer.
 */
public class SetupScreen extends Screen {
    private static final String[][] CATEGORIES = {
            {"game", "minecraft:clock"},
            {"hunt", "minecraft:recovery_compass"},
            {"legends", "minecraft:nether_star"},
            {"twists", "minecraft:ender_eye"},
    };
    /** Réglage → interrupteur dont il dépend (grisé quand l'interrupteur est coupé). */
    private static final Map<String, String> DEPENDS = Map.of("traitor_chance", "traitor");

    private static final int SCREEN = 0xFF1E3628;
    private static final int SCREEN_LINE = 0xFF182C21;
    private static final int SCREEN_TEXT = 0xFF8FE3A8;
    private static final int CARD = 0xFF2A4A36;
    private static final int CARD_HOVER = 0xFF356049;
    private static final int CARD_OFF = 0xFF243A2E;
    private static final int OUTLINE = 0xFF101014;
    private static final int RED = 0xFFD6262E, RED_L = 0xFFF66864, RED_D = 0xFF840E16;
    private static final int CARD_H = 30;
    private static final int GAP = 4;

    private final OpenSetupPayload info;
    private final Map<String, SetupOption> options = new LinkedHashMap<>();
    private final Map<String, Integer> initial = new LinkedHashMap<>();
    private final List<PokeButton> tabs = new ArrayList<>();
    private String category = "game";
    private int scroll;
    private int age;

    // Disposition (calculée dans init)
    private int px, py, pw, ph;
    private int gx, gy, gw, gh;
    private int cols, cardW;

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
        pw = Math.min(392, width - 12);
        ph = Math.min(236, height - 10);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        int sideW = pw >= 330 ? 88 : 70;
        gx = px + sideW + 10;
        gy = py + 24;
        gw = px + pw - 6 - gx;
        gh = ph - 24 - 34;
        cols = gw >= 250 ? 2 : 1;
        cardW = (gw - 8 - (cols - 1) * GAP) / cols;

        int ty = py + 24;
        for (String[] c : CATEGORIES) {
            String id = c[0];
            PokeButton b = new PokeButton(px + 6, ty, sideW, 20,
                    Component.literal("    ").append(Component.translatable("setup.cobblemonmanhunt.cat." + id)),
                    btn -> selectCategory(id), PokeButton.DARK);
            b.setSelected(id.equals(category));
            tabs.add(addRenderableWidget(b));
            ty += 23;
        }

        int by = py + ph - 26;
        int right = px + pw - 6;
        int startW = Math.min(104, pw / 4 + 10);
        addRenderableWidget(new PokeButton(right - startW, by, startW, 20,
                Component.literal("▶ ").append(Component.translatable(info.running() ? "setup.cobblemonmanhunt.restart"
                        : "setup.cobblemonmanhunt.start")), b -> send(StartGamePayload.START), PokeButton.GREEN));
        int x = right - startW - 4;
        addRenderableWidget(new PokeButton(x - 58, by, 58, 20, Component.translatable("setup.cobblemonmanhunt.save"),
                b -> send(StartGamePayload.SAVE), PokeButton.DARK));
        x -= 62;
        if (info.running()) {
            addRenderableWidget(new PokeButton(x - 54, by, 54, 20, Component.literal("■ ")
                    .append(Component.translatable("setup.cobblemonmanhunt.stop_short")), b -> send(StartGamePayload.STOP), RED_D));
            x -= 58;
        }
        addRenderableWidget(new PokeButton(x - 48, by, 48, 20, Component.translatable("gui.cancel"), b -> onClose(),
                0xFF5A5A66));
        summaryRight = x - 52;
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int summaryRight;

    private void selectCategory(String id) {
        category = id;
        scroll = 0;
        for (int i = 0; i < tabs.size(); i++) tabs.get(i).setSelected(CATEGORIES[i][0].equals(id));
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

    private int visibleRows() {
        return Math.max(1, (gh - 16 + GAP) / (CARD_H + GAP));
    }

    private int maxScroll() {
        return Math.max(0, rows() - visibleRows());
    }

    private boolean enabled(SetupOption o) {
        String dep = DEPENDS.get(o.key());
        if (dep == null) return true;
        SetupOption d = options.get(dep);
        return d == null || d.value() != 0;
    }

    // ---------------------------------------------------------------- textes

    private Component valueText(SetupOption o) {
        int v = o.value();
        return switch (o.kind()) {
            case SetupOption.BOOL -> Component.translatable(v != 0 ? "setup.cobblemonmanhunt.on" : "setup.cobblemonmanhunt.off");
            case SetupOption.MINUTES -> Component.literal(v + " min");
            case SetupOption.PERCENT -> Component.literal(v + " %");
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

    private int value(String key, int fallback) {
        SetupOption o = options.get(key);
        return o == null ? fallback : o.value();
    }

    /** Résumé en trois lignes courtes : qui et combien de temps, l'objectif, les rebondissements. */
    private List<Component> summary() {
        Component dot = Component.literal("  ·  ").withStyle(s -> s.withColor(0xFFFFB0A8));
        int prey = value("prey", 0);
        String name = prey < info.players().size() ? info.players().get(prey) : "?";
        return List.of(
                Component.translatable("setup.cobblemonmanhunt.sum.prey", name, Math.max(0, info.players().size() - 1)),
                Component.empty().append(Component.translatable("setup.cobblemonmanhunt.sum.goal", value("goal", 6), value("duration", 90)))
                        .append(dot).append(Component.translatable("setup.cobblemonmanhunt.sum.truce", value("truce", 10))),
                Component.translatable(value("traitor", 0) != 0
                        ? "setup.cobblemonmanhunt.sum.traitor" : "setup.cobblemonmanhunt.sum.no_traitor"));
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void tick() {
        age++;
    }

    private float intro(float partialTick) {
        float t = Math.min(1f, (age + partialTick) / 6f);
        return 1 - (1 - t) * (1 - t);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        float k = intro(partialTick);
        g.pose().pushPose();
        g.pose().translate(0, (1 - k) * 16, 0);
        int my = mouseY - Math.round((1 - k) * 16);
        drawShell(g);
        drawHeader(g);
        drawSidebarExtras(g);
        drawGrid(g, mouseX, my);
        drawFooter(g);
        for (var c : children()) if (c instanceof net.minecraft.client.gui.components.Renderable r) r.render(g, mouseX, my, partialTick);
        // Icônes des catégories, par-dessus les boutons
        for (int i = 0; i < tabs.size(); i++) {
            PokeButton b = tabs.get(i);
            g.pose().pushPose();
            g.pose().translate(b.getX() + 3, b.getY() + 2, 0);
            g.renderItem(icon(CATEGORIES[i][1]), 0, 0);
            g.pose().popPose();
        }
        SetupOption hovered = cardAt(mouseX, my);
        if (hovered != null) {
            List<Component> tip = new ArrayList<>();
            tip.add(label(hovered).copy().withStyle(s -> s.withColor(0xFFFFC83D)));
            for (var line : font.split(description(hovered), 200)) {
                tip.add(Component.literal(toString(line)).withStyle(s -> s.withColor(0xFFC8C8C8)));
            }
            g.renderComponentTooltip(font, tip, mouseX, my);
        }
        g.pose().popPose();
    }

    private static String toString(net.minecraft.util.FormattedCharSequence seq) {
        StringBuilder sb = new StringBuilder();
        seq.accept((i, style, cp) -> {
            sb.appendCodePoint(cp);
            return true;
        });
        return sb.toString();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
    }

    /** Coque rouge du Pokédex, avec reflets et ombre. */
    private void drawShell(GuiGraphics g) {
        int x = px, y = py, w = pw, h = ph;
        g.fill(x + 3, y + 3, x + w + 3, y + h + 3, 0x66000000);
        g.fill(x, y, x + w, y + h, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, RED);
        g.fill(x + 1, y + 1, x + w - 1, y + 3, RED_L);
        g.fill(x + 1, y + 1, x + 3, y + h - 1, RED_L);
        g.fill(x + 1, y + h - 3, x + w - 1, y + h - 1, RED_D);
        g.fill(x + w - 3, y + 1, x + w - 1, y + h - 1, RED_D);
        // Séparation entre l'en-tête et le corps
        g.fill(x + 3, y + 19, x + w - 3, y + 20, RED_D);
        g.fill(x + 3, y + 20, x + w - 3, y + 21, RED_L);
    }

    private void drawHeader(GuiGraphics g) {
        // Grand voyant bleu + trois petits voyants, comme le Gamble Dex
        int lx = px + 10, ly = py + 10;
        g.fill(lx - 6, ly - 6, lx + 7, ly + 7, OUTLINE);
        g.fill(lx - 5, ly - 5, lx + 6, ly + 6, 0xFFE8E8EE);
        g.fill(lx - 4, ly - 4, lx + 5, ly + 5, 0xFF2D8FE0);
        g.fill(lx - 3, ly - 3, lx + 1, ly + 1, 0xFF9AD4FF);
        int[] leds = {0xFFFF5050, 0xFFFFD040, 0xFF50D060};
        for (int i = 0; i < 3; i++) {
            int bx = px + 22 + i * 6;
            g.fill(bx, py + 5, bx + 4, py + 9, OUTLINE);
            g.fill(bx + 1, py + 6, bx + 3, py + 8, leds[i]);
        }
        g.drawString(font, Component.literal("COBBLEMON MANHUNT"), px + 42, py + 6, 0xFFFFFFFF, true);
        // À droite : joueurs connectés, état de la partie
        Component state;
        int stateColor;
        if (info.running()) {
            int s = info.secondsLeft();
            state = Component.translatable("setup.cobblemonmanhunt.state.running", String.format("%d:%02d", s / 60, s % 60));
            stateColor = 0xFFFFE27A;
        } else {
            state = Component.translatable("setup.cobblemonmanhunt.state.ready");
            stateColor = 0xFF8FFFB0;
        }
        Component players = Component.translatable("setup.cobblemonmanhunt.players", info.players().size());
        int sw = font.width(state) + 8;
        int sx = px + pw - 6 - sw;
        g.fill(sx, py + 4, sx + sw, py + 16, OUTLINE);
        g.fill(sx + 1, py + 5, sx + sw - 1, py + 15, RED_D);
        g.drawString(font, state, sx + 4, py + 6, stateColor, false);
        int pwid = font.width(players);
        if (sx - pwid - 8 > px + 42 + font.width("COBBLEMON MANHUNT")) {
            g.drawString(font, players, sx - pwid - 6, py + 6, 0xFFFFE0DC, false);
        }
    }

    /** Sous les catégories : la liste des joueurs connectés, sur un petit écran. */
    private void drawSidebarExtras(GuiGraphics g) {
        int top = py + 24 + CATEGORIES.length * 23 + 2;
        int bottom = py + ph - 32;
        int w = gx - 10 - (px + 6);
        if (bottom - top < 24) return;
        int x = px + 6;
        g.fill(x, top, x + w, bottom, OUTLINE);
        g.fill(x + 1, top + 1, x + w - 1, bottom - 1, SCREEN);
        g.drawString(font, Component.translatable("setup.cobblemonmanhunt.players_title"), x + 4, top + 4, SCREEN_TEXT, false);
        int y = top + 15;
        for (String name : info.players()) {
            if (y + 9 > bottom - 2) {
                g.drawString(font, "…", x + 4, y - 2, 0xFFC8C8C8, false);
                break;
            }
            g.fill(x + 4, y + 2, x + 7, y + 5, 0xFF50D060);
            g.drawString(font, font.plainSubstrByWidth(name, w - 14), x + 10, y, 0xFFE8E8EE, false);
            y += 10;
        }
    }

    private void drawGrid(GuiGraphics g, int mouseX, int mouseY) {
        int x = gx, y = gy;
        g.fill(x - 1, y - 1, x + gw + 1, y + gh + 1, OUTLINE);
        g.fill(x, y, x + gw, y + gh, SCREEN);
        for (int ly = y + 2; ly < y + gh; ly += 3) g.fill(x, ly, x + gw, ly + 1, SCREEN_LINE);
        g.drawString(font, Component.translatable("setup.cobblemonmanhunt.cat." + category).getString().toUpperCase(),
                x + 5, y + 4, SCREEN_TEXT, false);

        List<SetupOption> list = visible();
        int vis = visibleRows();
        for (int i = 0; i < list.size(); i++) {
            int row = i / cols - scroll, col = i % cols;
            if (row < 0 || row >= vis) continue;
            int cx = x + 4 + col * (cardW + GAP), cy = y + 15 + row * (CARD_H + GAP);
            drawCard(g, list.get(i), cx, cy, mouseX, mouseY);
        }
        // Barre de défilement
        if (maxScroll() > 0) {
            int track = gh - 18;
            int knob = Math.max(10, track * vis / rows());
            int ky = y + 15 + (track - knob) * scroll / maxScroll();
            g.fill(x + gw - 4, y + 15, x + gw - 2, y + 15 + track, SCREEN_LINE);
            g.fill(x + gw - 4, ky, x + gw - 2, ky + knob, SCREEN_TEXT);
        }
    }

    private void drawCard(GuiGraphics g, SetupOption o, int x, int y, int mouseX, int mouseY) {
        boolean on = enabled(o);
        boolean hover = mouseX >= x && mouseX < x + cardW && mouseY >= y && mouseY < y + CARD_H;
        g.fill(x, y, x + cardW, y + CARD_H, OUTLINE);
        g.fill(x + 1, y + 1, x + cardW - 1, y + CARD_H - 1, !on ? CARD_OFF : hover ? CARD_HOVER : CARD);
        g.fill(x + 1, y + 1, x + cardW - 1, y + 2, 0x30FFFFFF);
        // Réglage modifié depuis l'ouverture : coin doré
        if (!initial.get(o.key()).equals(o.value())) {
            g.fill(x + cardW - 5, y + 1, x + cardW - 1, y + 2, McGui.GOLD);
            g.fill(x + cardW - 2, y + 1, x + cardW - 1, y + 5, McGui.GOLD);
        }
        g.renderItem(icon(o.icon()), x + 5, y + 7);
        int textX = x + 25;
        int maxText = cardW - (textX - x) - 6;
        String name = font.plainSubstrByWidth(label(o).getString(), maxText);
        g.drawString(font, name, textX, y + 5, on ? 0xFFFFFFFF : 0xFF8A9A90, false);
        Component val = valueText(o);
        int valColor = o.kind() == SetupOption.BOOL ? (o.value() != 0 ? 0xFF8FFFB0 : 0xFFFF8A8A) : McGui.GOLD;
        g.drawString(font, val, textX, y + 17, on ? valColor : 0xFF6A7A70, false);

        if (o.kind() == SetupOption.BOOL) {
            // Interrupteur
            int sx = x + cardW - 26, sy = y + 16;
            boolean v = o.value() != 0;
            g.fill(sx, sy, sx + 20, sy + 10, OUTLINE);
            g.fill(sx + 1, sy + 1, sx + 19, sy + 9, v ? 0xFF2FAE4E : 0xFF7A2228);
            int kx = v ? sx + 10 : sx + 1;
            g.fill(kx, sy + 1, kx + 9, sy + 9, 0xFFE8E8EE);
            g.fill(kx, sy + 8, kx + 9, sy + 9, 0xFFA8A8B4);
        } else {
            boolean canDown = o.value() > o.min(), canUp = o.value() < o.max();
            stepButton(g, x + cardW - 29, y + 15, "−", canDown, mouseX, mouseY);
            stepButton(g, x + cardW - 15, y + 15, "+", canUp, mouseX, mouseY);
        }
    }

    private void stepButton(GuiGraphics g, int x, int y, String s, boolean active, int mouseX, int mouseY) {
        boolean hover = active && mouseX >= x && mouseX < x + 12 && mouseY >= y && mouseY < y + 12;
        g.fill(x, y, x + 12, y + 12, OUTLINE);
        g.fill(x + 1, y + 1, x + 11, y + 11, !active ? 0xFF3A3A42 : hover ? 0xFF5A5A66 : 0xFF46464F);
        g.fill(x + 1, y + 1, x + 11, y + 2, 0x40FFFFFF);
        g.drawString(font, s, x + 6 - font.width(s) / 2, y + 2, active ? 0xFFFFFFFF : 0xFF707078, false);
    }

    private void drawFooter(GuiGraphics g) {
        int x = px + 6, y = py + ph - 28;
        int w = summaryRight - x;
        if (w < 40) return;
        g.fill(x, y, x + w, y + 24, OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + 23, RED_D);
        // Résumé en trois lignes, en petit
        List<Component> lines = summary();
        g.pose().pushPose();
        g.pose().translate(x + 4, y + 3, 0);
        g.pose().scale(0.7f, 0.7f, 1f);
        int maxW = (int) ((w - 8) / 0.7f);
        for (int i = 0; i < lines.size(); i++) {
            var line = font.split(lines.get(i), maxW);
            if (!line.isEmpty()) g.drawString(font, line.get(0), 0, i * 10, 0xFFFFE0DC, false);
        }
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- souris

    private SetupOption cardAt(double mouseX, double mouseY) {
        List<SetupOption> list = visible();
        for (int i = 0; i < list.size(); i++) {
            int row = i / cols - scroll, col = i % cols;
            if (row < 0 || row >= visibleRows()) continue;
            int cx = gx + 4 + col * (cardW + GAP), cy = gy + 15 + row * (CARD_H + GAP);
            if (mouseX >= cx && mouseX < cx + cardW && mouseY >= cy && mouseY < cy + CARD_H) return list.get(i);
        }
        return null;
    }

    private int cardX(SetupOption o) {
        int i = visible().indexOf(o);
        return gx + 4 + (i % cols) * (cardW + GAP);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double my = mouseY - (1 - intro(0)) * 16;
        SetupOption o = cardAt(mouseX, my);
        if (o != null && button == 0) {
            int next = o.value();
            if (o.kind() == SetupOption.BOOL) {
                next = o.value() != 0 ? 0 : 1;
            } else {
                int step = hasShiftDown() ? o.step() * 5 : o.step();
                int cx = cardX(o);
                if (mouseX >= cx + cardW - 29 && mouseX < cx + cardW - 17) next = o.value() - step;
                else if (mouseX >= cx + cardW - 15 && mouseX < cx + cardW - 3) next = o.value() + step;
                else return true;
                // Les pas « ronds » (5 en 5…) retombent sur un multiple du pas.
                if (step > 1 && o.min() % step == 0) next = Math.round(next / (float) step) * step;
            }
            set(o, next);
            return true;
        }
        return super.mouseClicked(mouseX, my, button);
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
        if (mouseX >= gx && mouseX < gx + gw && mouseY >= gy && mouseY < gy + gh + 16) {
            scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
