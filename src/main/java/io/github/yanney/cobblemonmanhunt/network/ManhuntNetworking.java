package io.github.yanney.cobblemonmanhunt.network;

import io.github.yanney.cobblemonmanhunt.game.ChaseBattles;
import io.github.yanney.cobblemonmanhunt.game.GameSetup;
import io.github.yanney.cobblemonmanhunt.game.Twists;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Paquets : menu de début de partie, tableau personnel, scènes et notifications, touches d'action. */
public final class ManhuntNetworking {
    private ManhuntNetworking() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(OpenSetupPayload.TYPE, OpenSetupPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(HudPayload.TYPE, HudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ScenePayload.TYPE, ScenePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NoticePayload.TYPE, NoticePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StartGamePayload.TYPE, StartGamePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ActionPayload.TYPE, ActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StartGamePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.getServer().execute(() -> GameSetup.receive(player, payload));
        });
        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.getServer().execute(() -> act(player, payload.action()));
        });
    }

    private static void act(ServerPlayer player, int action) {
        switch (action) {
            case ActionPayload.CHALLENGE -> ChaseBattles.challenge(player);
            case ActionPayload.DECOY -> Twists.useDecoy(player);
            case ActionPayload.COUNTER_HUNT -> Twists.startCounterHunt(player);
            default -> {}
        }
    }
}
