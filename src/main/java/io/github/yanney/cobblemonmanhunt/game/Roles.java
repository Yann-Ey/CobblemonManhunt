package io.github.yanney.cobblemonmanhunt.game;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Qui est qui : un chassé, et des chasseurs (la Team Rocket) avec chacun un pouvoir.
 * Les choix faits avant la partie sont gardés d'une partie à l'autre ; ce qui manque est complété au lancement.
 */
public final class Roles {
    /** Pouvoir d'un chasseur. */
    public enum Power {
        PISTEUR, BRACONNIER, COSTAUD;

        public Component displayName() {
            return Component.translatable("role.cobblemonmanhunt." + name().toLowerCase(java.util.Locale.ROOT))
                    .withStyle(ChatFormatting.RED);
        }

        public Component description() {
            return Component.translatable("role.cobblemonmanhunt." + name().toLowerCase(java.util.Locale.ROOT) + ".desc");
        }
    }

    private static final String TEAM_PREY = "manhunt_chasse", TEAM_ROCKET = "manhunt_rocket";

    /** Choix faits avant la partie (menu ou commande). */
    private static UUID chosenPrey;
    private static final Map<UUID, Power> CHOSEN = new LinkedHashMap<>();

    private static UUID prey;
    private static final Map<UUID, Power> HUNTERS = new LinkedHashMap<>();

    private Roles() {}

    static JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("prey", prey.toString());
        o.add("hunters", new Gson().toJsonTree(HUNTERS));
        return o;
    }

    static void load(JsonObject saved) {
        prey = UUID.fromString(saved.get("prey").getAsString());
        HUNTERS.clear();
        HUNTERS.putAll(new Gson().fromJson(saved.get("hunters"), new TypeToken<LinkedHashMap<UUID, Power>>() {}));
    }

    public static void choosePrey(UUID id) {
        chosenPrey = id;
        CHOSEN.remove(id);
    }

    public static void choosePower(UUID id, Power power) {
        CHOSEN.put(id, power);
        if (id.equals(chosenPrey)) chosenPrey = null;
    }

    /** Le chassé de la prochaine partie : choisi, sinon l'hôte du monde, sinon le premier connecté. */
    public static ServerPlayer nextPrey(MinecraftServer server) {
        ServerPlayer first = null;
        ServerPlayer host = null;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            if (p.getUUID().equals(chosenPrey)) return p;
            if (host == null && server.isSingleplayerOwner(p.getGameProfile())) host = p;
            if (first == null) first = p;
        }
        return host != null ? host : first;
    }

    /** Distribue les rôles. Renvoie false s'il manque un joueur. */
    public static boolean assign(MinecraftServer server, Random random) {
        clear(server);
        ServerPlayer hunted = nextPrey(server);
        if (hunted == null) return false;
        List<ServerPlayer> others = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p != hunted && !p.isSpectator()) others.add(p);
        if (others.isEmpty()) return false;
        prey = hunted.getUUID();
        // Chacun un pouvoir différent tant qu'il en reste.
        List<Power> free = new ArrayList<>(List.of(Power.values()));
        for (ServerPlayer p : others) free.remove(CHOSEN.get(p.getUUID()));
        Collections.shuffle(free, random);
        for (ServerPlayer p : others) {
            Power power = CHOSEN.get(p.getUUID());
            if (power == null) power = free.isEmpty() ? Power.values()[random.nextInt(3)] : free.remove(0);
            HUNTERS.put(p.getUUID(), power);
        }
        applyTeams(server);
        return true;
    }

    public static void clear(MinecraftServer server) {
        prey = null;
        HUNTERS.clear();
        Scoreboard board = server.getScoreboard();
        for (String name : List.of(TEAM_PREY, TEAM_ROCKET)) {
            PlayerTeam team = board.getPlayerTeam(name);
            if (team != null) board.removePlayerTeam(team);
        }
    }

    /** Couleurs des pseudos ; le pseudo du chassé est caché aux chasseurs (il ne se voit pas à travers les arbres). */
    static void applyTeams(MinecraftServer server) {
        Scoreboard board = server.getScoreboard();
        PlayerTeam blue = board.addPlayerTeam(TEAM_PREY);
        blue.setColor(ChatFormatting.AQUA);
        blue.setNameTagVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
        PlayerTeam rocket = board.addPlayerTeam(TEAM_ROCKET);
        rocket.setColor(ChatFormatting.RED);
        rocket.setPlayerPrefix(Component.literal("[R] ").withStyle(ChatFormatting.DARK_RED));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (isPrey(p)) board.addPlayerToTeam(p.getScoreboardName(), blue);
            else if (isHunter(p)) board.addPlayerToTeam(p.getScoreboardName(), rocket);
        }
    }

    public static boolean isPrey(ServerPlayer p) {
        return p.getUUID().equals(prey);
    }

    public static boolean isHunter(ServerPlayer p) {
        return HUNTERS.containsKey(p.getUUID());
    }

    public static Power power(ServerPlayer p) {
        return HUNTERS.get(p.getUUID());
    }

    /** Le chassé s'il est connecté, sinon null. */
    public static ServerPlayer prey(MinecraftServer server) {
        return prey == null ? null : server.getPlayerList().getPlayer(prey);
    }

    /** Les chasseurs connectés. */
    public static List<ServerPlayer> hunters(MinecraftServer server) {
        List<ServerPlayer> list = new ArrayList<>();
        for (UUID id : HUNTERS.keySet()) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) list.add(p);
        }
        return list;
    }
}
