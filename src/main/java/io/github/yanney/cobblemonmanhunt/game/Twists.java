package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.events.pokeball.PokemonCatchRateEvent;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.JsonObject;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Rebondissements : le traître et la contre-chasse à mi-partie, et les leurres Zoroark du chassé. */
public final class Twists {
    private static final String DECOY_TAG = "cobblemonmanhunt_leurre";

    private static boolean midDone;
    private static UUID traitor;
    private static boolean counterReady;
    private static int counterLeft;
    private static int decoysLeft;
    private static PokemonEntity decoy;
    private static int decoyLeft;

    private Twists() {}

    /** Un leurre resté dans le monde après un plantage est retiré. */
    static void discardLeftover(PokemonEntity entity) {
        if (entity != decoy && isDecoy(entity.getPokemon())) entity.discard();
    }

    static JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("midDone", midDone);
        if (traitor != null) o.addProperty("traitor", traitor.toString());
        o.addProperty("counterReady", counterReady);
        o.addProperty("counterLeft", counterLeft);
        o.addProperty("decoysLeft", decoysLeft);
        return o;
    }

    static void load(JsonObject saved) {
        reset();
        midDone = saved.get("midDone").getAsBoolean();
        traitor = saved.has("traitor") ? UUID.fromString(saved.get("traitor").getAsString()) : null;
        counterReady = saved.get("counterReady").getAsBoolean();
        counterLeft = saved.get("counterLeft").getAsInt();
        decoysLeft = saved.get("decoysLeft").getAsInt();
    }

    public static void reset() {
        midDone = false;
        traitor = null;
        counterReady = false;
        counterLeft = 0;
        decoysLeft = ManhuntConfig.get().twists.decoys;
        removeDecoy();
    }

    /** Fin de la traque : plus de leurre ni de contre-chasse, le traître reste connu. */
    static void endHunt() {
        counterReady = false;
        counterLeft = 0;
        removeDecoy();
    }

    public static void second(MinecraftServer server) {
        if (counterLeft > 0 && --counterLeft == 0) {
            Show.signAll(server, Say.t("counter.over").copy().withStyle(ChatFormatting.RED), Say.t("counter.over_sub"));
        }
        if (decoy != null && (--decoyLeft <= 0 || decoy.isRemoved())) {
            ServerPlayer prey = Roles.prey(server);
            if (prey != null) prey.displayClientMessage(Say.t("decoy.over").copy().withStyle(ChatFormatting.GRAY), true);
            removeDecoy();
        }
    }

    // ---------------------------------------------------------------- mi-partie

    public static boolean midDone() {
        return midDone;
    }

    public static void mid(MinecraftServer server) {
        midDone = true;
        ManhuntConfig.TwistSettings cfg = ManhuntConfig.get().twists;
        Random random = GameManager.random();
        List<ServerPlayer> hunters = Roles.hunters(server);
        ServerPlayer prey = Roles.prey(server);
        // Un seul chasseur : pas de traître possible.
        if (cfg.traitor && hunters.size() >= 2) {
            if (random.nextInt(100) < cfg.traitorChance) traitor = hunters.get(random.nextInt(hunters.size())).getUUID();
            for (ServerPlayer h : hunters) {
                boolean is = h.getUUID().equals(traitor);
                Show.sign(h, Say.t(is ? "traitor.you" : "traitor.not_you").copy().withStyle(is ? ChatFormatting.DARK_PURPLE : ChatFormatting.RED),
                        Say.t(is ? "traitor.you_sub" : "traitor.not_you_sub"));
                if (is) h.sendSystemMessage(Say.t("traitor.rules").copy().withStyle(ChatFormatting.DARK_PURPLE));
                Say.sound(h, SoundEvents.ELDER_GUARDIAN_CURSE, 1f);
            }
            Say.chat(server, Say.t("traitor.rumor").copy().withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (cfg.counterHunt && prey != null) {
            counterReady = true;
            Show.sign(prey, Say.t("counter.ready").copy().withStyle(ChatFormatting.AQUA), Say.t("counter.ready_sub"));
            Say.sound(prey, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f);
        }
    }

    public static ServerPlayer traitor(MinecraftServer server) {
        return traitor == null ? null : server.getPlayerList().getPlayer(traitor);
    }

    public static boolean isTraitor(ServerPlayer p) {
        return p.getUUID().equals(traitor);
    }

    // ---------------------------------------------------------------- contre-chasse

    public static boolean counterReady() {
        return counterReady;
    }

    public static boolean counterHuntActive() {
        return counterLeft > 0;
    }

    public static int counterLeft() {
        return counterLeft;
    }

    public static boolean startCounterHunt(ServerPlayer p) {
        if (!GameManager.hunting() || !Roles.isPrey(p) || !counterReady) {
            p.displayClientMessage(Say.t("counter.not_ready").copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        counterReady = false;
        counterLeft = ManhuntConfig.get().twists.counterHuntSeconds;
        MinecraftServer server = p.getServer();
        for (ServerPlayer o : server.getPlayerList().getPlayers()) {
            Show.sign(o, Say.t("counter.title").copy().withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
                    Say.t(Roles.isPrey(o) ? "counter.prey" : "counter.hunters", counterLeft / 60));
        }
        Say.soundAll(server, SoundEvents.ENDER_DRAGON_GROWL, 1.2f);
        return true;
    }

    // ---------------------------------------------------------------- leurre

    public static int decoysLeft() {
        return decoysLeft;
    }

    public static boolean isDecoy(Pokemon pk) {
        return pk != null && pk.getPersistentData().getBoolean(DECOY_TAG);
    }

    public static Vec3 decoyPosition() {
        return decoy == null || decoy.isRemoved() ? null : decoy.position();
    }

    public static boolean useDecoy(ServerPlayer p) {
        if (!GameManager.hunting() || !Roles.isPrey(p) || decoysLeft <= 0 || decoy != null) {
            p.displayClientMessage(Say.t("decoy.unavailable").copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        Species zoroark = PokemonSpecies.getByName("zoroark");
        if (zoroark == null) {
            CobblemonManhunt.LOGGER.error("Zoroark introuvable : pas de leurre");
            return false;
        }
        Pokemon pk = zoroark.create(50);
        pk.getPersistentData().putBoolean(DECOY_TAG, true);
        PokemonEntity entity = new PokemonEntity(p.serverLevel(), pk, CobblemonEntities.POKEMON);
        entity.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0f);
        entity.setInvulnerable(true);
        entity.setPersistenceRequired();
        p.serverLevel().addFreshEntity(entity);
        p.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 40, 0.5, 1, 0.5, 0.02);
        decoy = entity;
        decoysLeft--;
        decoyLeft = ManhuntConfig.get().twists.decoySeconds;
        p.displayClientMessage(Say.t("decoy.placed", decoyLeft).copy().withStyle(ChatFormatting.LIGHT_PURPLE), true);
        Say.sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f);
        return true;
    }

    private static void removeDecoy() {
        if (decoy != null) decoy.discard();
        decoy = null;
        decoyLeft = 0;
    }

    static void onCatchRate(PokemonCatchRateEvent event) {
        if (isDecoy(event.getPokemonEntity().getPokemon())) event.setCatchRate(0f);
    }
}
