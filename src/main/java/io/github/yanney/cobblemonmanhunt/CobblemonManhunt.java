package io.github.yanney.cobblemonmanhunt;

import io.github.yanney.cobblemonmanhunt.command.ManhuntCommands;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.game.ArenaStructure;
import io.github.yanney.cobblemonmanhunt.game.GameEvents;
import io.github.yanney.cobblemonmanhunt.game.GameManager;
import io.github.yanney.cobblemonmanhunt.network.ManhuntNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cobblemon Manhunt : un joueur doit réunir 6 légendaires pendant que ses amis, la Team Rocket, le traquent.
 * Un seul combat perdu et c'est fini.
 */
public class CobblemonManhunt implements ModInitializer {
    public static final String MOD_ID = "cobblemonmanhunt";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ManhuntConfig.load();
        ManhuntNetworking.register();
        GameEvents.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> ManhuntCommands.register(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GameManager.tick(server);
            ArenaStructure.tickPaste(server);
            ArenaStructure.tickLights(server);
        });
        ArenaStructure.register();
        ServerLifecycleEvents.SERVER_STARTED.register(GameManager::restore);
        ServerLifecycleEvents.SERVER_STOPPING.register(GameManager::shutdown);
        PlayerSaves.register();
        LOGGER.info("Cobblemon Manhunt chargé");
    }
}
