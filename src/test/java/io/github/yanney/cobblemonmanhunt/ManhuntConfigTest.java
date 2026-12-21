package io.github.yanney.cobblemonmanhunt;

import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.game.Roles;
import io.github.yanney.cobblemonmanhunt.game.Tracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les réglages par défaut respectent la conception validée par Yann (22/12) et restent cohérents. */
class ManhuntConfigTest {
    private final ManhuntConfig config = new ManhuntConfig();

    @Test
    void goalIsReachable() {
        assertEquals(6, config.legends.goal);
        assertTrue(config.legends.total > config.legends.goal, "il faut de la marge si la Team Rocket en vole");
        assertTrue(config.legends.species.size() >= config.legends.total, "assez d'espèces différentes");
        int needed = config.legends.total * (config.legends.lifetimeSeconds + config.legends.pauseSeconds);
        assertTrue(needed <= (config.game.defaultMinutes - config.game.truceMinutes) * 60 + config.legends.lifetimeSeconds,
                "les apparitions doivent tenir dans la partie");
    }

    @Test
    void bountyMakesTheTrackerFaster() {
        assertEquals(30, Tracker.delay(config, Roles.Power.COSTAUD, 0));
        assertEquals(15, Tracker.delay(config, Roles.Power.COSTAUD, 5));
        assertEquals(15, Tracker.delay(config, Roles.Power.PISTEUR, 0));
        assertEquals(config.hunt.trackerMinSeconds, Tracker.delay(config, Roles.Power.PISTEUR, 9), "jamais sous le minimum");
    }

    @Test
    void onlyPokemonBattlesCountByDefault() {
        assertTrue(!config.game.playerDamage);
    }
}
