package io.github.yanney.cobblemonmanhunt.game;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Partie en cours, écrite dans le dossier du monde (cobblemonmanhunt/partie.json) : un plantage ou un retour au menu
 * en plein tournage ne la fait pas perdre. Au retour, elle attend en pause que tous les joueurs soient là.
 */
final class SavedGame {
    private static final Map<UUID, String> PLAYERS = new LinkedHashMap<>();
    private static boolean paused;

    private SavedGame() {}

    /** Note les joueurs à attendre si la partie est coupée. */
    static void remember(MinecraftServer server) {
        PLAYERS.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isSpectator()) PLAYERS.put(p.getUUID(), p.getGameProfile().getName());
        }
    }

    static boolean paused() {
        return paused;
    }

    /** Oublie les joueurs et la pause ; le fichier reste. */
    static void clear() {
        PLAYERS.clear();
        paused = false;
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(CobblemonManhunt.MOD_ID).resolve("partie.json");
    }

    static void write(MinecraftServer server, JsonObject state) {
        JsonObject names = new JsonObject();
        PLAYERS.forEach((id, name) -> names.addProperty(id.toString(), name));
        state.add("players", names);
        Path file = file(server);
        // Fichier à part puis renommé : un plantage pendant l'écriture laisse la sauvegarde précédente intacte.
        Path part = file.resolveSibling("partie.json.tmp");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(part, state.toString());
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            CobblemonManhunt.LOGGER.warn("Partie en cours non sauvegardée", e);
        }
    }

    /**
     * Enregistre le monde et les joueurs, comme Minecraft le fait seul toutes les 5 minutes. Sans ça, une coupure en
     * début de partie rend la partie mais pas les objets que le mod vient de donner.
     */
    static void saveWorld(MinecraftServer server) {
        server.saveEverything(true, false, false);
    }

    /** Lit la partie coupée et la met en pause ; null s'il n'y en a pas, ou si le fichier est illisible. */
    static JsonObject read(MinecraftServer server) {
        clear();
        Path file = file(server);
        if (!Files.isRegularFile(file)) return null;
        try {
            JsonObject state = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : state.getAsJsonObject("players").entrySet()) {
                PLAYERS.put(UUID.fromString(e.getKey()), e.getValue().getAsString());
            }
            paused = true;
            return state;
        } catch (IOException | RuntimeException e) {
            CobblemonManhunt.LOGGER.warn("Partie en cours illisible : {}", file, e);
            clear();
            return null;
        }
    }

    static void delete(MinecraftServer server) {
        try {
            Files.deleteIfExists(file(server));
        } catch (IOException e) {
            CobblemonManhunt.LOGGER.warn("Ancienne partie non effacée", e);
        }
    }

    /** Une fois par seconde pendant la pause : dit qui manque. Renvoie true quand tout le monde est revenu. */
    static boolean everyoneBack(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0 || server.getPlayerList().getPlayers().isEmpty()) return false;
        List<String> missing = new ArrayList<>();
        PLAYERS.forEach((id, name) -> {
            if (server.getPlayerList().getPlayer(id) == null) missing.add(name);
        });
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (missing.isEmpty()) break;
            p.displayClientMessage(Component.translatable("game.cobblemonmanhunt.paused", String.join(", ", missing))
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        return missing.isEmpty();
    }

    /** Fin de la pause ; false s'il n'y en avait pas. */
    static boolean unpause(MinecraftServer server) {
        if (!paused) return false;
        paused = false;
        server.getPlayerList().broadcastSystemMessage(Component.translatable("game.cobblemonmanhunt.resumed")
                .withStyle(ChatFormatting.GREEN), false);
        return true;
    }
}
