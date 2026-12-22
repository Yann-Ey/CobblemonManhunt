package io.github.yanney.cobblemonmanhunt.client;

import com.cobblemon.mod.common.api.gui.GuiUtilsKt;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.client.gui.PokemonGuiUtilsKt;
import com.cobblemon.mod.common.client.gui.ProfileTransformType;
import com.cobblemon.mod.common.client.render.models.blockbench.FloatingState;
import com.cobblemon.mod.common.entity.PoseType;
import com.cobblemon.mod.common.pokemon.RenderablePokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload.Mon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/**
 * Image d'un Pokémon pour les scènes et la barre de boss : le pixel art du pack de textures {@code fairground}
 * ({@code textures/pokemon/<numéro>.png}, suivi de {@code s} pour un shiny), sinon le modèle 3D de Cobblemon.
 * Ces images ne sont pas redistribuables : elles restent dans un pack à part, jamais dans le mod.
 */
final class PokeArt {
    private static final int HEAD = 32;
    private static final Map<String, PokeArt> CACHE = new HashMap<>();

    /** Taille du dessin, bords transparents retirés. */
    final int w, h;
    private final ResourceLocation image, white, head;
    private final RenderablePokemon model;
    private final FloatingState state = new FloatingState();

    private PokeArt(ResourceLocation image, ResourceLocation white, ResourceLocation head, int w, int h, RenderablePokemon model) {
        this.image = image;
        this.white = white;
        this.head = head;
        this.w = w;
        this.h = h;
        this.model = model;
    }

    static PokeArt of(Mon mon) {
        return CACHE.computeIfAbsent(mon.species() + "/" + mon.dex() + mon.aspects(), k -> load(mon));
    }

    /** Oublie les images, par exemple pour prendre en compte un pack ajouté entre-temps. */
    static void clear() {
        for (PokeArt art : CACHE.values()) {
            if (art.image == null) continue;
            for (ResourceLocation id : new ResourceLocation[]{art.image, art.white, art.head}) {
                Minecraft.getInstance().getTextureManager().release(id);
            }
        }
        CACHE.clear();
    }

    private static ResourceLocation file(String folder, String name) {
        return ResourceLocation.fromNamespaceAndPath("fairground", "textures/" + folder + "/" + name + ".png");
    }

    private static PokeArt load(Mon mon) {
        if (mon.dex() > 0) {
            String name = mon.dex() + (mon.shiny() ? "s" : "");
            try (NativeImage full = read(file("pokemon", name))) {
                if (full != null) return fromImage(mon, name, full);
            } catch (IOException e) {
                CobblemonManhunt.LOGGER.warn("Image illisible pour {}", mon.species(), e);
            }
        }
        Species species = PokemonSpecies.INSTANCE.getByIdentifier(mon.species());
        RenderablePokemon model = species == null ? null : new RenderablePokemon(species, new HashSet<>(mon.aspects()), ItemStack.EMPTY);
        return new PokeArt(null, null, null, 80, 80, model);
    }

    private static NativeImage read(ResourceLocation id) throws IOException {
        var resource = Minecraft.getInstance().getResourceManager().getResource(id);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open()) {
            return NativeImage.read(in);
        }
    }

    private static PokeArt fromImage(Mon mon, String name, NativeImage full) throws IOException {
        int x0 = full.getWidth(), y0 = full.getHeight(), x1 = -1, y1 = -1;
        for (int y = 0; y < full.getHeight(); y++) {
            for (int x = 0; x < full.getWidth(); x++) {
                if (full.getPixelRGBA(x, y) >>> 24 < 100) continue;
                x0 = Math.min(x0, x);
                y0 = Math.min(y0, y);
                x1 = Math.max(x1, x);
                y1 = Math.max(y1, y);
            }
        }
        if (x1 < 0) throw new IOException("image vide : " + name);
        int w = x1 - x0 + 1, h = y1 - y0 + 1;
        NativeImage crop = new NativeImage(w, h, true), white = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = full.getPixelRGBA(x0 + x, y0 + y);
                if (c >>> 24 < 100) continue;
                crop.setPixelRGBA(x, y, c | 0xFF000000);
                white.setPixelRGBA(x, y, 0xFFFFFFFF);
            }
        }
        return new PokeArt(upload(name, crop), upload(name + "_white", white), upload(name + "_head", head(name, crop)), w, h, null);
    }

    /** Portrait de 32 pixels : recadré à la main dans le pack ({@code textures/heads}), sinon le haut du dessin. */
    private static NativeImage head(String name, NativeImage crop) throws IOException {
        NativeImage ready = read(file("heads", name));
        if (ready != null && ready.getWidth() == HEAD && ready.getHeight() == HEAD) return ready;
        if (ready != null) ready.close();
        NativeImage out = new NativeImage(HEAD, HEAD, true);
        int left = (crop.getWidth() - HEAD) / 2;
        for (int y = 0; y < HEAD; y++) {
            for (int x = 0; x < HEAD; x++) {
                int sx = x + left, sy = y - 2;
                boolean inside = sx >= 0 && sy >= 0 && sx < crop.getWidth() && sy < crop.getHeight();
                int c = inside ? crop.getPixelRGBA(sx, sy) : 0;
                out.setPixelRGBA(x, y, c >>> 24 == 0 ? 0xFF3A2430 : c);
            }
        }
        return out;
    }

    private static ResourceLocation upload(String name, NativeImage img) {
        return Minecraft.getInstance().getTextureManager().register("fairground_" + name, new DynamicTexture(img));
    }

    /** Dessin centré en {@code cx}, posé sur {@code bottom}, agrandi {@code k} fois, avec un contour de {@code border}. */
    void draw(Stage st, int cx, int bottom, float k, int border, int borderColor) {
        if (image == null) {
            model(st, cx, bottom, k, 1);
            return;
        }
        silhouettes(st, cx, bottom, k, border, borderColor);
        blit(st.g, image, cx, bottom, k);
    }

    /** Ombre d'une seule couleur, avec un contour. */
    void silhouette(Stage st, int cx, int bottom, float k, int color, int border, int borderColor) {
        if (image == null) {
            model(st, cx, bottom, k, (color >> 16 & 0xFF) / 255f);
            return;
        }
        silhouettes(st, cx, bottom, k, border, borderColor);
        tint(st.g, color);
        blit(st.g, white, cx, bottom, k);
        st.g.setColor(1, 1, 1, 1);
    }

    private void silhouettes(Stage st, int cx, int bottom, float k, int border, int color) {
        if (border == 0) return;
        tint(st.g, color);
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) if (i != 0 || j != 0) blit(st.g, white, cx + i * border, bottom + j * border, k);
        }
        st.g.setColor(1, 1, 1, 1);
    }

    private static void tint(GuiGraphics g, int color) {
        g.setColor((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, 1);
    }

    private void blit(GuiGraphics g, ResourceLocation texture, int cx, int bottom, float k) {
        int dw = Math.round(w * k), dh = Math.round(h * k);
        if (dw > 0 && dh > 0) g.blit(texture, cx - dw / 2, bottom - dh, dw, dh, 0, 0, w, h, w, h);
    }

    private void model(Stage st, int cx, int bottom, float k, float light) {
        if (model == null || k <= 0) return;
        st.g.flush();
        st.g.pose().pushPose();
        st.g.pose().translate(cx, bottom - h * k, 150 * k);
        profile(st.g, 46 * k, light);
        st.g.pose().popPose();
        // Le modèle a du relief : sans ça, il traverserait ce qu'on dessine ensuite par-dessus.
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    private void profile(GuiGraphics g, float scale, float light) {
        PokemonGuiUtilsKt.drawProfilePokemon(model, g.pose(), new Quaternionf().rotationXYZ(.23f, .6f, 0), PoseType.PROFILE, state,
                Minecraft.getInstance().getTimer().getRealtimeDeltaTicks(), scale, ProfileTransformType.PROFILE, true, light, light, light, 1, 0, 0, 15);
        g.flush();
    }

    /** Portrait de 32 pixels aux coins ronds, sans contour. */
    void head(GuiGraphics g, int x, int y, int radius) {
        for (int row = 0; row < HEAD; row++) {
            int in = FairGui.inset(row, HEAD, radius), rw = HEAD - 2 * in;
            if (head == null) g.fill(x + in, y + row, x + in + rw, y + row + 1, 0xFF3A2430);
            else g.blit(head, x + in, y + row, in, row, rw, 1, HEAD, HEAD);
        }
        if (head != null || model == null) return;
        g.flush();
        g.enableScissor(x + 1, y + 1, x + HEAD - 1, y + HEAD - 1);
        g.pose().pushPose();
        g.pose().translate(x + HEAD / 2f, y, 150);
        // Le même cadrage sur la tête que dans l'équipe de Cobblemon.
        state.setCurrentAspects(model.getAspects());
        GuiUtilsKt.drawPosablePortrait(model.getSpecies().getResourceIdentifier(), g.pose(), 20, model.getForm().getBaseScale(), false, state,
                Minecraft.getInstance().getTimer().getRealtimeDeltaTicks());
        g.flush();
        g.pose().popPose();
        g.disableScissor();
    }
}
