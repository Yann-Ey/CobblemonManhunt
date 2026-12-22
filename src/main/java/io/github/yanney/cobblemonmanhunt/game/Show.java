package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonmanhunt.network.NoticePayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload.Mon;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Tout ce que la partie montre aux joueurs : enseignes, duel, entrée d'un légendaire, Panthéon et notifications.
 * Un client sans le mod reçoit à la place un titre ou un message de Minecraft.
 */
public final class Show {
    private Show() {}

    /** Enseigne qui tombe du haut de l'écran. */
    static void sign(ServerPlayer p, Component title, Component subtitle) {
        send(p, new ScenePayload(ScenePayload.SIGN, title, subtitle, 0, List.of(), List.of()), title, subtitle);
    }

    static void signAll(MinecraftServer server, Component title, Component subtitle) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sign(p, title, subtitle);
    }

    /** Une seconde du compte à rebours : un grand chiffre, sans rien cacher du jeu. */
    static void count(ServerPlayer p, int seconds, Component subtitle) {
        Component number = Component.literal(String.valueOf(seconds)).withStyle(ChatFormatting.RED);
        send(p, new ScenePayload(ScenePayload.COUNT, number, Component.empty(), 0, List.of(), List.of()), number, subtitle);
    }

    /** Écran de duel ; compter {@link ScenePayload#VERSUS_TICKS} avant de lancer le combat. */
    static void versus(List<ServerPlayer> viewers, ServerPlayer a, ServerPlayer b) {
        Component title = Say.t("challenge.title").copy().withStyle(ChatFormatting.RED);
        Component names = Say.t("challenge.vs", a.getDisplayName(), b.getDisplayName()).copy().withStyle(ChatFormatting.GOLD);
        ScenePayload scene = new ScenePayload(ScenePayload.VERSUS, title, names, 0,
                List.of(GameStats.side(a), GameStats.side(b)), List.of());
        for (ServerPlayer p : viewers) send(p, scene, title, names);
    }

    /** Entrée d'un légendaire. */
    static void boss(ServerPlayer p, Pokemon pokemon, Component title, Component subtitle) {
        send(p, new ScenePayload(ScenePayload.BOSS, title, subtitle, 0, List.of(), List.of(mon(pokemon))), title, subtitle);
    }

    /** Panthéon : les gagnants, leurs Pokémon et les scores de chacun. */
    public static void hall(MinecraftServer server, List<ServerPlayer> winners, Component title) {
        if (winners.isEmpty()) return;
        List<ServerPlayer> all = new ArrayList<>(winners);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!winners.contains(p) && !p.isSpectator()) all.add(p);
        // Six places : à deux gagnants, chacun montre ses trois premiers Pokémon.
        List<ServerPlayer> shown = winners.subList(0, Math.min(2, winners.size()));
        List<Mon> team = new ArrayList<>();
        for (ServerPlayer w : shown) Parties.list(w).stream().limit(6 / shown.size()).map(Show::mon).forEach(team::add);
        ScenePayload scene = new ScenePayload(ScenePayload.HALL, title, Component.empty(), winners.size(),
                all.stream().map(GameStats::side).toList(), team);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            send(p, scene, title.copy().withStyle(ChatFormatting.GOLD), Component.empty());
        }
    }

    private static void send(ServerPlayer p, ScenePayload scene, Component title, Component subtitle) {
        if (ServerPlayNetworking.canSend(p, ScenePayload.TYPE)) ServerPlayNetworking.send(p, scene);
        else Say.title(p, title, subtitle);
    }

    public static Mon mon(Pokemon pk) {
        boolean normal = pk.getForm().getName().equals(pk.getSpecies().getStandardForm().getName());
        return new Mon(pk.getDisplayName(false), pk.getSpecies().getResourceIdentifier(),
                normal ? pk.getSpecies().getNationalPokedexNumber() : 0, List.copyOf(pk.getAspects()), pk.getLevel());
    }

    /** Notification à tout le monde, avec la tête du joueur concerné ; {@code chat} est la phrase entière, sans le mod. */
    static void notice(ServerPlayer about, Component text, Component chat) {
        for (ServerPlayer p : about.getServer().getPlayerList().getPlayers()) notice(p, NoticePayload.FACE, about, text, chat);
    }

    /** Notification à tout le monde, avec une image. */
    static void notice(MinecraftServer server, int icon, Component text, Component chat) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) notice(p, icon, null, text, chat);
    }

    static void notice(ServerPlayer to, int icon, ServerPlayer about, Component text, Component chat) {
        if (!ServerPlayNetworking.canSend(to, NoticePayload.TYPE)) {
            to.sendSystemMessage(chat);
            return;
        }
        ServerPlayNetworking.send(to, new NoticePayload(icon, about == null ? "" : about.getGameProfile().getName(), text));
    }
}
