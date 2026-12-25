package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleFaintedEvent;
import com.cobblemon.mod.common.api.events.battles.BattleStartedEvent;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.api.events.pokeball.PokemonCatchRateEvent;
import com.cobblemon.mod.common.api.events.pokemon.ExperienceGainedEvent;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** Branche les règles du mod sur les événements de Cobblemon et de Fabric. */
public final class GameEvents {
    private GameEvents() {}

    public static void register() {
        CobblemonEvents.BATTLE_STARTED_PRE.subscribe(Priority.HIGH, (Consumer<BattleStartedEvent.Pre>) ChaseBattles::onBattleStart);
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.NORMAL, (Consumer<BattleVictoryEvent>) event -> {
            if (!GameManager.running()) return;
            ChaseBattles.onVictory(event);
            ArenaBattles.onVictory(event);
        });
        CobblemonEvents.BATTLE_FAINTED.subscribe(Priority.NORMAL, (Consumer<BattleFaintedEvent>) Legends::onFainted);
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, (Consumer<PokemonCapturedEvent>) Legends::onCaptured);
        CobblemonEvents.POKEMON_CATCH_RATE.subscribe(Priority.NORMAL, (Consumer<PokemonCatchRateEvent>) event -> {
            Legends.onCatchRate(event);
            Twists.onCatchRate(event);
        });
        CobblemonEvents.EXPERIENCE_GAINED_EVENT_PRE.subscribe(Priority.NORMAL,
                (Consumer<ExperienceGainedEvent.Pre>) GameEvents::onExperience);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
                !(GameManager.running() && !ManhuntConfig.get().game.playerDamage && victim instanceof ServerPlayer
                        && source.getEntity() instanceof ServerPlayer && source.getEntity() != victim));
        // Une mort coupe le combat final : personne ne prend de dégâts au stade (sauf /kill et le vide).
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
                !(GameManager.running() && !GameManager.hunting() && victim instanceof ServerPlayer
                        && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)));
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof PokemonEntity pokemon)) return;
            // Au tick suivant : un légendaire ou un leurre tout juste créé est alors connu de la partie.
            world.getServer().tell(new TickTask(world.getServer().getTickCount(), () -> {
                Legends.discardLeftover(pokemon);
                Twists.discardLeftover(pokemon);
            }));
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> {
            if (GameManager.hunting() && to.dimension() != Level.OVERWORLD) blockPortal(player);
        });
    }

    private static void onExperience(ExperienceGainedEvent.Pre event) {
        if (!GameManager.running() || !event.getSource().isBattle()) return;
        if (!GameManager.hunting()) {
            // Au stade, tout le monde reste au même niveau : sans ça, le chassé passe au-dessus après deux ou trois duels.
            event.cancel();
            return;
        }
        event.setExperience((int) Math.round(event.getExperience() * ManhuntConfig.get().game.battleXpMultiplier));
    }

    /** Pas de fuite dans le Nether ni dans l'End : la traque se passe dans le monde normal. */
    private static void blockPortal(ServerPlayer player) {
        player.getServer().execute(() -> {
            GameManager.backToOverworld(player);
            player.setPortalCooldown();
            player.sendSystemMessage(Say.t("game.portal").copy().withStyle(ChatFormatting.RED));
        });
    }
}
