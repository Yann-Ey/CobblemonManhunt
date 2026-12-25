package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.events.battles.BattleFaintedEvent;
import com.cobblemon.mod.common.api.events.pokeball.PokemonCatchRateEvent;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.network.HudPayload;
import io.github.yanney.cobblemonmanhunt.network.NoticePayload;
import net.minecraft.ChatFormatting;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Les légendaires de la partie : un seul à la fois, loin du chassé, signalé par un faisceau et une flèche.
 * Le chassé le voit en premier, puis le Braconnier, puis toute la Team Rocket. N'importe qui peut le capturer.
 */
public final class Legends {
    /** Marque posée sur le Pokémon : identifiant de la partie. */
    private static final String TAG = "cobblemonmanhunt_partie";
    private static final int TICKET_RADIUS = 3;
    /** Au-delà, le légendaire est ramené à son point (il ne doit pas sortir de la zone chargée). */
    private static final double TETHER = 24;
    /** En blocs : distance où la barre de vie du légendaire s'affiche. */
    private static final double BAR_RANGE = 48;
    private static final TicketType<ChunkPos> TICKET =
            TicketType.create("cobblemonmanhunt_legendaire", Comparator.comparingLong(ChunkPos::toLong));

    private static final List<Species> QUEUE = new ArrayList<>();
    private static int gameId;
    private static int spawned;
    private static int pause = -1;

    // Légendaire en cours
    private static Species current;
    private static ServerLevel level;
    private static BlockPos spot;
    private static boolean grounded;
    private static UUID entityId;
    private static int age;
    private static int missing;

    private Legends() {}

    /** Un légendaire resté dans le monde après un plantage est retiré : la reprise en fait venir un nouveau. */
    static void discardLeftover(PokemonEntity entity) {
        Pokemon pk = entity.getPokemon();
        if (pk.getPersistentData().contains(TAG) && !pk.isPlayerOwned() && !entity.getUUID().equals(entityId)) entity.discard();
    }

    static JsonObject save() {
        JsonArray queue = new JsonArray();
        // Le légendaire en cours repassera en premier, au même niveau.
        if (current != null) queue.add(current.getResourceIdentifier().toString());
        for (Species s : QUEUE) queue.add(s.getResourceIdentifier().toString());
        JsonObject o = new JsonObject();
        o.addProperty("gameId", gameId);
        o.addProperty("spawned", current == null ? spawned : spawned - 1);
        o.addProperty("pause", current == null ? pause : 0);
        o.add("queue", queue);
        return o;
    }

    static void load(JsonObject saved) {
        release(true);
        gameId = saved.get("gameId").getAsInt();
        spawned = saved.get("spawned").getAsInt();
        pause = saved.get("pause").getAsInt();
        QUEUE.clear();
        for (JsonElement id : saved.getAsJsonArray("queue")) {
            Species s = PokemonSpecies.getByIdentifier(ResourceLocation.parse(id.getAsString()));
            if (s != null) QUEUE.add(s);
        }
    }

    public static void reset(int newGameId, Random random) {
        release(true);
        gameId = newGameId;
        spawned = 0;
        pause = -1;
        QUEUE.clear();
        for (String id : ManhuntConfig.get().legends.species) {
            Species s = PokemonSpecies.getByName(id);
            if (s != null && s.getImplemented()) QUEUE.add(s);
            else CobblemonManhunt.LOGGER.warn("Légendaire inconnu ou sans modèle, ignoré : {}", id);
        }
        Collections.shuffle(QUEUE, random);
    }

    /** Fin de la traque : le légendaire en cours disparaît, les marques restent valables (compte final). */
    static void clearCurrent() {
        release(true);
    }

    public static boolean isFromThisGame(Pokemon pk) {
        return gameId != 0 && pk.getPersistentData().getInt(TAG) == gameId;
    }

    /** Plus aucun légendaire à venir ni en cours. */
    public static boolean exhausted() {
        return current == null && (spawned >= ManhuntConfig.get().legends.total || QUEUE.isEmpty());
    }

    /** Une fois par seconde, après la trêve. */
    public static void second(MinecraftServer server) {
        ManhuntConfig.LegendSettings cfg = ManhuntConfig.get().legends;
        if (current == null) {
            if (exhausted()) return;
            if (pause > 0 && --pause > 0) return;
            choose(server);
            return;
        }
        age++;
        if (!grounded) {
            tryGround();
        } else if (!keepAlive()) {
            return;
        }
        announce(server, cfg);
        boolean busy = entity() instanceof PokemonEntity pe && pe.isBattling();
        if (age >= cfg.lifetimeSeconds && !busy) {
            Component text = Say.t("legend.fled", name());
            Show.notice(server, NoticePayload.STAR, text, text.copy().withStyle(ChatFormatting.GRAY));
            finish(true);
        }
    }

    /** Tire un point sur terre, dans la bordure, à bonne distance du chassé. */
    private static void choose(MinecraftServer server) {
        ServerPlayer prey = Roles.prey(server);
        if (prey == null || prey.level().dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        ManhuntConfig.LegendSettings cfg = ManhuntConfig.get().legends;
        ServerLevel lvl = prey.serverLevel();
        Random random = GameManager.random();
        BlockPos fallback = null;
        for (int i = 0; i < 64; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double dist = cfg.minDistance + random.nextDouble() * (cfg.maxDistance - cfg.minDistance);
            BlockPos pos = BlockPos.containing(prey.getX() + Math.cos(angle) * dist, 64, prey.getZ() + Math.sin(angle) * dist);
            if (!lvl.getWorldBorder().isWithinBounds(pos)) continue;
            if (fallback == null) fallback = pos;
            Holder<Biome> biome = lvl.getUncachedNoiseBiome(pos.getX() >> 2, 16, pos.getZ() >> 2);
            if (biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER)) continue;
            begin(lvl, pos);
            return;
        }
        begin(lvl, fallback != null ? fallback : prey.blockPosition());
    }

    private static void begin(ServerLevel lvl, BlockPos pos) {
        current = QUEUE.remove(0);
        level = lvl;
        spot = pos;
        grounded = false;
        entityId = null;
        age = 0;
        missing = 0;
        spawned++;
        ChunkPos chunk = new ChunkPos(pos);
        lvl.getChunkSource().addRegionTicket(TICKET, chunk, TICKET_RADIUS, chunk);
        CobblemonManhunt.LOGGER.info("Légendaire {} : {} vers {}", spawned, current.getName(), pos.toShortString());
    }

    /** /manhunt debug legendaire : le suivant apparaît près de ce joueur, tout de suite. */
    public static boolean force(ServerPlayer near) {
        if (QUEUE.isEmpty()) return false;
        release(true);
        begin(near.serverLevel(), near.blockPosition().offset(6, 0, 0));
        return true;
    }

    /** Pose le Pokémon dès que le terrain est généré et chargé (jamais de blocage du serveur). */
    private static void tryGround() {
        ChunkPos chunk = new ChunkPos(spot);
        if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null || !level.isPositionEntityTicking(spot)) return;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spot.getX(), spot.getZ());
        spot = new BlockPos(spot.getX(), y, spot.getZ());
        // Le stade est collé dès l'avant-dernier légendaire : le point le plus haut peut être son toit.
        Vec3 under = ArenaZone.groundUnder(level, spot);
        if (under != null) spot = BlockPos.containing(under);
        spawnEntity();
        grounded = true;
    }

    /** Niveau du légendaire en cours : les suivants sont de plus en plus forts. */
    private static int levelNow() {
        ManhuntConfig.LegendSettings cfg = ManhuntConfig.get().legends;
        return Math.min(100, cfg.firstLevel + cfg.levelStep * (spawned - 1));
    }

    private static void spawnEntity() {
        Pokemon pk = current.create(levelNow());
        pk.getPersistentData().putInt(TAG, gameId);
        PokemonEntity entity = new PokemonEntity(level, pk, CobblemonEntities.POKEMON);
        Vec3 at = Vec3.atBottomCenterOf(spot);
        entity.moveTo(at.x, at.y, at.z, 0f, 0f);
        entity.setPersistenceRequired();
        entity.setInvulnerable(true);
        entity.setGlowingTag(true);
        level.addFreshEntity(entity);
        entityId = entity.getUUID();
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y + 1, at.z, 3, 0.5, 1, 0.5, 0);
    }

    private static Entity entity() {
        return entityId == null || level == null ? null : level.getEntity(entityId);
    }

    /** Ramène le légendaire s'il s'éloigne, le refait s'il a disparu. Renvoie false s'il n'est plus là pour de bon. */
    private static boolean keepAlive() {
        Entity e = entity();
        if (e instanceof PokemonEntity pe && pe.isAlive()) {
            missing = 0;
            Vec3 home = Vec3.atBottomCenterOf(spot);
            if (!pe.isBattling() && pe.position().distanceTo(home) > TETHER) pe.teleportTo(home.x, home.y, home.z);
            return true;
        }
        // Dans une Poké Ball ou en cours de capture, l'entité peut disparaître un instant.
        if (++missing < 20) return true;
        missing = 0;
        spawnEntity();
        return true;
    }

    private static void announce(MinecraftServer server, ManhuntConfig.LegendSettings cfg) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (age != Math.max(1, headStart(p, cfg))) continue;
            Component title = name().copy().withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD);
            Component subtitle = Say.t(Roles.isPrey(p) ? "legend.appears_prey" : "legend.appears", cfg.headStartSeconds);
            Show.boss(p, entity() instanceof PokemonEntity pe ? pe.getPokemon() : current.create(levelNow()), title, subtitle);
            // Lue après l'entrée du légendaire ; un client sans le mod a déjà le titre.
            if (ServerPlayNetworking.canSend(p, NoticePayload.TYPE)) {
                Component text = Roles.isPrey(p) ? Say.t("notice.legend_prey", cfg.headStartSeconds) : Say.t("notice.legend");
                Show.notice(p, NoticePayload.STAR, null, text, text);
            }
            Say.sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2f);
        }
    }

    /** Secondes d'attente avant que ce joueur voie le légendaire. */
    static int headStart(ServerPlayer p, ManhuntConfig.LegendSettings cfg) {
        if (!Roles.isHunter(p)) return 0;
        if (Roles.power(p) == Roles.Power.BRACONNIER) {
            return cfg.headStartSeconds * ManhuntConfig.get().roles.poacherHeadStartPercent / 100;
        }
        return cfg.headStartSeconds;
    }

    public static boolean visibleTo(ServerPlayer p) {
        return current != null && age >= Math.max(1, headStart(p, ManhuntConfig.get().legends));
    }

    public static Vec3 position() {
        Entity e = entity();
        return e != null ? e.position() : Vec3.atBottomCenterOf(spot);
    }

    public static Component name() {
        return current == null ? Component.empty() : current.getTranslatedName();
    }

    /** Barre de vie du légendaire, pour un joueur qui l'a vu apparaître et qui est près de lui. */
    static Optional<HudPayload.Boss> bar(ServerPlayer p) {
        if (!visibleTo(p) || !(entity() instanceof PokemonEntity e) || e.level() != p.level() || p.distanceTo(e) > BAR_RANGE) {
            return Optional.empty();
        }
        Pokemon pk = e.getPokemon();
        return Optional.of(new HudPayload.Boss(Show.mon(pk), pk.getCurrentHealth() * 1000 / Math.max(1, pk.getMaxHealth())));
    }

    public static int fleesIn() {
        return Math.max(0, ManhuntConfig.get().legends.lifetimeSeconds - age);
    }

    // ---------------------------------------------------------------- événements Cobblemon

    static void onCatchRate(PokemonCatchRateEvent event) {
        if (isFromThisGame(event.getPokemonEntity().getPokemon())) {
            event.setCatchRate(ManhuntConfig.get().legends.catchRate);
        }
    }

    static void onCaptured(PokemonCapturedEvent event) {
        Pokemon pk = event.getPokemon();
        if (!GameManager.hunting() || !isFromThisGame(pk)) return;
        ServerPlayer p = event.getPlayer();
        MinecraftServer server = p.getServer();
        boolean prey = Roles.isPrey(p);
        ChatFormatting color = prey ? ChatFormatting.AQUA : ChatFormatting.RED;
        Show.notice(p, Say.t("notice.caught", pk.getDisplayName(false)).copy().withStyle(color),
                Say.t(prey ? "legend.caught_prey" : "legend.caught_hunter", p.getDisplayName(), pk.getDisplayName(false))
                        .copy().withStyle(color));
        Say.soundAll(server, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, prey ? 1f : 0.7f);
        GameStats.legend(p);
        finish(false);
    }

    /** Mis K.O. en combat sauvage : il est perdu pour tout le monde. */
    static void onFainted(BattleFaintedEvent event) {
        Pokemon killed = event.getKilled().getOriginalPokemon();
        if (!GameManager.hunting() || current == null || !isFromThisGame(killed) || killed.isPlayerOwned()) return;
        for (ServerPlayer p : event.getBattle().getPlayers()) {
            Show.notice(p, Say.t("notice.fainted", killed.getDisplayName(false)),
                    Say.t("legend.fainted", p.getDisplayName(), killed.getDisplayName(false)).copy().withStyle(ChatFormatting.GRAY));
            break;
        }
        // L'entité est retirée par Cobblemon à la fin du combat.
        finish(false);
    }

    private static void finish(boolean discard) {
        release(discard);
        pause = ManhuntConfig.get().legends.pauseSeconds;
    }

    private static void release(boolean discard) {
        if (current == null) return;
        if (discard && entity() instanceof PokemonEntity pe && pe.getOwnerUUID() == null) pe.discard();
        ChunkPos chunk = new ChunkPos(spot);
        level.getChunkSource().removeRegionTicket(TICKET, chunk, TICKET_RADIUS, chunk);
        current = null;
        entityId = null;
        level = null;
    }
}
