package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ce que le client sait de la partie : le dernier tableau reçu. */
public final class ClientGameState {
    /** Dernier tableau reçu (null : pas de partie). */
    static HudPayload hud;
    /** Ce fichier existe quand le tableau est caché : le choix de la touche H reste d'un lancement à l'autre. */
    private static final Path HUD_HIDDEN = FabricLoader.getInstance().getConfigDir().resolve("cobblemonmanhunt-tableau-cache");
    static boolean hudVisible = !Files.exists(HUD_HIDDEN);

    private ClientGameState() {}

    static void toggleHud() {
        hudVisible = !hudVisible;
        try {
            if (hudVisible) Files.deleteIfExists(HUD_HIDDEN);
            else if (!Files.exists(HUD_HIDDEN)) Files.createFile(HUD_HIDDEN);
        } catch (IOException e) {
            CobblemonManhunt.LOGGER.warn("Choix d'affichage du tableau non enregistré", e);
        }
    }

    static void onHud(HudPayload payload) {
        hud = payload.phase() == HudPayload.PHASE_NONE ? null : payload;
    }

    static void disconnect() {
        hud = null;
        Scenes.clear();
        Notices.clear();
        PokeArt.clear();
    }

    static boolean inBattle() {
        return com.cobblemon.mod.common.client.CobblemonClient.INSTANCE.getBattle() != null;
    }
}
