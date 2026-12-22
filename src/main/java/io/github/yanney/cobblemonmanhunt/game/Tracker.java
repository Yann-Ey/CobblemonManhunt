package io.github.yanney.cobblemonmanhunt.game;

import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Le traqueur de la Team Rocket : chaque chasseur reçoit régulièrement un relevé de la position du chassé.
 * La prime (légendaires détenus) et le pouvoir du Pisteur raccourcissent l'attente ; le leurre trompe tout le monde.
 */
public final class Tracker {
    private static final Map<UUID, Vec3> LAST = new HashMap<>();
    private static final Map<UUID, Integer> NEXT = new HashMap<>();

    private Tracker() {}

    public static void reset() {
        LAST.clear();
        NEXT.clear();
    }

    /** Secondes entre deux relevés pour ce pouvoir, avec ce nombre de légendaires chez le chassé. */
    public static int delay(ManhuntConfig cfg, Roles.Power power, int legends) {
        int s = cfg.hunt.trackerSeconds - cfg.hunt.bountySecondsPerLegend * legends;
        if (power == Roles.Power.PISTEUR) s = s * cfg.roles.trackerPercent / 100;
        return Math.max(cfg.hunt.trackerMinSeconds, s);
    }

    /** Une fois par seconde, après la trêve. */
    public static void second(MinecraftServer server) {
        ServerPlayer prey = Roles.prey(server);
        if (prey == null) return;
        ManhuntConfig cfg = ManhuntConfig.get();
        boolean jammed = Twists.counterHuntActive();
        Vec3 decoy = Twists.decoyPosition();
        boolean live = cfg.hunt.flyingReveals && decoy == null && Parties.flying(prey);
        int legends = Parties.legends(prey).size();
        for (ServerPlayer h : Roles.hunters(server)) {
            UUID id = h.getUUID();
            if (jammed) {
                LAST.remove(id);
                NEXT.put(id, 0);
                continue;
            }
            int left = NEXT.getOrDefault(id, 0) - 1;
            if (live || left <= 0) {
                LAST.put(id, decoy != null ? decoy : prey.position());
                if (left <= 0) {
                    left = delay(cfg, Roles.power(h), legends);
                    Say.sound(h, SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f);
                }
            }
            NEXT.put(id, left);
        }
    }

    /** Dernier relevé reçu par ce chasseur (null : aucun). */
    public static Vec3 last(ServerPlayer hunter) {
        return LAST.get(hunter.getUUID());
    }

    public static int nextIn(ServerPlayer hunter) {
        return Math.max(0, NEXT.getOrDefault(hunter.getUUID(), 0));
    }
}
