package io.github.yanney.cobblemonmanhunt.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import io.github.yanney.cobblemonmanhunt.game.ArenaStructure;
import io.github.yanney.cobblemonmanhunt.game.ChaseBattles;
import io.github.yanney.cobblemonmanhunt.game.GameManager;
import io.github.yanney.cobblemonmanhunt.game.GameSetup;
import io.github.yanney.cobblemonmanhunt.game.Legends;
import io.github.yanney.cobblemonmanhunt.game.Roles;
import io.github.yanney.cobblemonmanhunt.game.Say;
import io.github.yanney.cobblemonmanhunt.game.Show;
import io.github.yanney.cobblemonmanhunt.game.Twists;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;

/**
 * /manhunt menu | start [minutes] | stop | stade
 * /manhunt chasse &lt;joueur&gt; ; /manhunt role &lt;joueur&gt; pisteur|braconnier|costaud
 * /manhunt arena build | save &lt;coin1&gt; &lt;coin2&gt; ; /manhunt setarena
 * /manhunt debug legendaire | mi-partie | pantheon | seed &lt;graine&gt;   (tests rapides et plan B en tournage)
 * /defi, /leurre, /contrechasse : mêmes actions que les touches, pour tous les joueurs.
 */
public final class ManhuntCommands {
    private ManhuntCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("defi").executes(ctx ->
                ChaseBattles.challenge(ctx.getSource().getPlayerOrException()) ? 1 : 0));
        dispatcher.register(Commands.literal("leurre").executes(ctx ->
                Twists.useDecoy(ctx.getSource().getPlayerOrException()) ? 1 : 0));
        dispatcher.register(Commands.literal("contrechasse").executes(ctx ->
                Twists.startCounterHunt(ctx.getSource().getPlayerOrException()) ? 1 : 0));

        var role = Commands.argument("joueur", EntityArgument.player());
        for (Roles.Power power : Roles.Power.values()) {
            role.then(Commands.literal(power.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                ServerPlayer p = EntityArgument.getPlayer(ctx, "joueur");
                Roles.choosePower(p.getUUID(), power);
                ctx.getSource().sendSuccess(() -> Say.t("role.chosen", p.getDisplayName(), power.displayName()), true);
                return 1;
            }));
        }
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("manhunt")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("menu").executes(ctx -> {
                    GameSetup.open(ctx.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("start")
                        .executes(ctx -> GameManager.start(ctx.getSource().getServer(),
                                ManhuntConfig.get().game.defaultMinutes) ? 1 : 0)
                        .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 1440)).executes(ctx ->
                                GameManager.start(ctx.getSource().getServer(), IntegerArgumentType.getInteger(ctx, "minutes")) ? 1 : 0)))
                .then(Commands.literal("resume").executes(ctx -> {
                    if (GameManager.resume(ctx.getSource().getServer())) return 1;
                    ctx.getSource().sendFailure(Component.translatable("game.cobblemonmanhunt.not_paused"));
                    return 0;
                }))
                .then(Commands.literal("stop").executes(ctx -> {
                    GameManager.stop(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Say.t("game.stopped"), true);
                    return 1;
                }))
                .then(Commands.literal("stade").executes(ctx -> {
                    if (GameManager.skipToStadium(ctx.getSource().getServer())) return 1;
                    ctx.getSource().sendFailure(Say.t("arena.not_now"));
                    return 0;
                }))
                .then(Commands.literal("chasse").then(Commands.argument("joueur", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer p = EntityArgument.getPlayer(ctx, "joueur");
                    Roles.choosePrey(p.getUUID());
                    ctx.getSource().sendSuccess(() -> Say.t("role.prey_chosen", p.getDisplayName()), true);
                    return 1;
                })))
                .then(Commands.literal("role").then(role))
                .then(Commands.literal("arena")
                        .then(Commands.literal("save")
                                .then(Commands.argument("from", BlockPosArgument.blockPos())
                                        .then(Commands.argument("to", BlockPosArgument.blockPos()).executes(ctx -> {
                                            CommandSourceStack src = ctx.getSource();
                                            BlockPos from = BlockPosArgument.getLoadedBlockPos(ctx, "from");
                                            BlockPos to = BlockPosArgument.getLoadedBlockPos(ctx, "to");
                                            try {
                                                String size = ArenaStructure.save(src.getLevel(), from, to, src.getPosition());
                                                ManhuntConfig.get().game.arenaDimension = src.getLevel().dimension().location().toString();
                                                ManhuntConfig.save();
                                                src.sendSuccess(() -> Component.translatable("arena.cobblemonmanhunt.structure_saved",
                                                        size, ArenaStructure.file().getFileName().toString()), true);
                                                return 1;
                                            } catch (ArenaStructure.TooBigException e) {
                                                src.sendFailure(Component.translatable("arena.cobblemonmanhunt.too_big",
                                                        e.volume, ArenaStructure.MAX_VOLUME));
                                                return 0;
                                            } catch (Exception e) {
                                                src.sendFailure(Component.literal(String.valueOf(e.getMessage())));
                                                return 0;
                                            }
                                        }))))
                        .then(Commands.literal("build").executes(ctx -> {
                            CommandSourceStack src = ctx.getSource();
                            if (!ArenaStructure.prepare(src.getServer())) {
                                src.sendFailure(Component.translatable("arena.cobblemonmanhunt.no_structure",
                                        ArenaStructure.file().toAbsolutePath().normalize() + " / "
                                                + ArenaStructure.gambleFile().toAbsolutePath().normalize()));
                                return 0;
                            }
                            ServerPlayer p = src.getPlayer();
                            if (p != null) {
                                var spawn = ArenaStructure.preparedSpawn();
                                p.teleportTo(ArenaStructure.preparedLevel(), spawn.x, spawn.y, spawn.z, p.getYRot(), p.getXRot());
                            }
                            ArenaStructure.reset();
                            src.sendSuccess(() -> Component.translatable("arena.cobblemonmanhunt.built"), true);
                            return 1;
                        })))
                .then(Commands.literal("setarena").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    ManhuntConfig.GameSettings c = ManhuntConfig.get().game;
                    c.arenaDimension = p.level().dimension().location().toString();
                    c.arenaX = p.getX();
                    c.arenaY = p.getY();
                    c.arenaZ = p.getZ();
                    c.arenaSet = true;
                    ManhuntConfig.save();
                    ctx.getSource().sendSuccess(() -> Component.translatable("arena.cobblemonmanhunt.saved",
                            String.format(java.util.Locale.ROOT, "%.0f %.0f %.0f", c.arenaX, c.arenaY, c.arenaZ)), true);
                    return 1;
                }))
                .then(Commands.literal("debug")
                        .then(Commands.literal("treve").executes(ctx -> {
                            GameManager.endTruce();
                            return 1;
                        }))
                        // Le prochain légendaire apparaît à côté de soi (la trêve se termine).
                        .then(Commands.literal("legendaire").executes(ctx -> {
                            if (!GameManager.hunting()) return 0;
                            GameManager.endTruce();
                            return Legends.force(ctx.getSource().getPlayerOrException()) ? 1 : 0;
                        }))
                        .then(Commands.literal("mi-partie").executes(ctx -> {
                            if (!GameManager.hunting()) return 0;
                            Twists.mid(ctx.getSource().getServer());
                            return 1;
                        }))
                        // Le Panthéon de fin, avec l'équipe et les scores actuels.
                        .then(Commands.literal("pantheon").executes(ctx -> {
                            Show.hall(ctx.getSource().getServer(), List.of(ctx.getSource().getPlayerOrException()), Say.t("end.prey_wins"));
                            return 1;
                        }))
                        .then(Commands.literal("seed")
                                .then(Commands.argument("graine", LongArgumentType.longArg()).executes(ctx -> {
                                    long seed = LongArgumentType.getLong(ctx, "graine");
                                    GameManager.forceSeed(seed);
                                    ctx.getSource().sendSuccess(() -> Say.t("debug.seed", seed), true);
                                    return 1;
                                }))));
        dispatcher.register(root);
    }
}
