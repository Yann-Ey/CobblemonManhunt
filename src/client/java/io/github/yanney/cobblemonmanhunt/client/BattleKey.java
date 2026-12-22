package io.github.yanney.cobblemonmanhunt.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.yanney.cobblemonmanhunt.CobblemonManhunt;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * La touche de combat de Cobblemon (R) est aussi prise par Iris, JEI, Axiom… et ne répond alors plus.
 * Au lancement, les autres raccourcis restés par défaut sur cette touche sont retirés ; une touche choisie
 * par le joueur n'est pas modifiée.
 */
final class BattleKey {
    private BattleKey() {}

    static void register() {
        ClientLifecycleEvents.CLIENT_STARTED.register(BattleKey::free);
    }

    private static void free(Minecraft client) {
        KeyMapping battle = null;
        for (KeyMapping key : client.options.keyMappings) {
            if (key.getName().equals("key.cobblemon.throwpartypokemon")) battle = key;
        }
        if (battle == null || battle.isUnbound()) return;
        boolean changed = false;
        for (KeyMapping key : client.options.keyMappings) {
            if (key == battle || !key.isDefault() || !battle.same(key)) continue;
            key.setKey(InputConstants.UNKNOWN);
            changed = true;
            CobblemonManhunt.LOGGER.info("Raccourci {} retiré : il bloquait la touche de combat de Cobblemon", key.getName());
        }
        if (!changed) return;
        KeyMapping.resetMapping();
        client.options.save();
    }
}
