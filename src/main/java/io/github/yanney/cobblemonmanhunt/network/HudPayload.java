package io.github.yanney.cobblemonmanhunt.network;

import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Serveur → client, deux fois par seconde : ce que ce joueur-là a le droit de voir.
 *
 * @param phase        {@link #PHASE_NONE} (cache tout), {@link #PHASE_HUNT} ou {@link #PHASE_STADIUM}
 * @param role         {@link #PREY}, {@link #HUNTER} ou {@link #WATCHER}
 * @param power        pouvoir du chasseur (ordre de Roles.Power), -1 sinon
 * @param secondsLeft  temps restant avant le stade
 * @param truceLeft    trêve restante, en secondes
 * @param legends      légendaires détenus par le chassé
 * @param trackerIn    secondes avant le prochain relevé, -1 si sans objet
 * @param blockedFor   secondes avant qu'un défi soit possible
 * @param finishIn     secondes pour finir son combat sauvage
 * @param heartbeat    0 : personne ; 1 à 100 : un chasseur de plus en plus près
 * @param counterReady contre-chasse disponible
 * @param counterLeft  contre-chasse en cours, secondes restantes
 * @param opponents    adversaires restants au stade
 * @param prey         nom du chassé
 * @param markers      points à indiquer (légendaire, cible)
 * @param boss         légendaire proche de ce joueur
 */
public record HudPayload(int phase, int role, int power, int secondsLeft, int truceLeft, int legends, int goal,
                         int trackerIn, int blockedFor, int finishIn, int heartbeat, int decoys, boolean counterReady,
                         int counterLeft, int opponents, String prey, List<Marker> markers,
                         Optional<Boss> boss) implements CustomPacketPayload {
    public static final int PHASE_NONE = 0, PHASE_HUNT = 1, PHASE_STADIUM = 2;
    public static final int PREY = 0, HUNTER = 1, WATCHER = 2;
    public static final int LEGEND = 0, TARGET = 1;

    /** Un point du monde à indiquer ; le nom est celui du joueur ou du légendaire. */
    public record Marker(int kind, Component name, int x, int y, int z) {}

    /** Barre de boss : le légendaire et ses PV restants en millièmes. */
    public record Boss(ScenePayload.Mon mon, int health) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Boss> CODEC = StreamCodec.composite(
                ScenePayload.Mon.CODEC, Boss::mon,
                ByteBufCodecs.VAR_INT, Boss::health,
                Boss::new);
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, Optional<Boss>> BOSS = ByteBufCodecs.optional(Boss.CODEC);

    public static final Type<HudPayload> TYPE = new Type<>(CobblemonManhunt.id("hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC = StreamCodec.of(HudPayload::write, HudPayload::read);

    private static void write(RegistryFriendlyByteBuf buf, HudPayload p) {
        for (int v : new int[]{p.phase, p.role, p.power, p.secondsLeft, p.truceLeft, p.legends, p.goal, p.trackerIn,
                p.blockedFor, p.finishIn, p.heartbeat, p.decoys}) buf.writeVarInt(v);
        buf.writeBoolean(p.counterReady);
        buf.writeVarInt(p.counterLeft);
        buf.writeVarInt(p.opponents);
        buf.writeUtf(p.prey);
        buf.writeVarInt(p.markers.size());
        for (Marker m : p.markers) {
            buf.writeVarInt(m.kind);
            ComponentSerialization.STREAM_CODEC.encode(buf, m.name);
            buf.writeInt(m.x);
            buf.writeInt(m.y);
            buf.writeInt(m.z);
        }
        BOSS.encode(buf, p.boss);
    }

    private static HudPayload read(RegistryFriendlyByteBuf buf) {
        int[] v = new int[12];
        for (int i = 0; i < v.length; i++) v[i] = buf.readVarInt();
        boolean counterReady = buf.readBoolean();
        int counterLeft = buf.readVarInt();
        int opponents = buf.readVarInt();
        String prey = buf.readUtf();
        int n = buf.readVarInt();
        List<Marker> markers = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            markers.add(new Marker(buf.readVarInt(), ComponentSerialization.STREAM_CODEC.decode(buf),
                    buf.readInt(), buf.readInt(), buf.readInt()));
        }
        return new HudPayload(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11],
                counterReady, counterLeft, opponents, prey, markers, BOSS.decode(buf));
    }

    public static HudPayload stopped() {
        return new HudPayload(PHASE_NONE, WATCHER, -1, 0, 0, 0, 0, -1, 0, 0, 0, 0, false, 0, 0, "", List.of(), Optional.empty());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
