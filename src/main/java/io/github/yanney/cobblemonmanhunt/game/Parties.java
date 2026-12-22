package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** Outils sur les équipes Cobblemon. */
public final class Parties {
    private Parties() {}

    public static PlayerPartyStore of(ServerPlayer p) {
        return Cobblemon.INSTANCE.getStorage().getParty(p);
    }

    public static List<Pokemon> list(ServerPlayer p) {
        List<Pokemon> out = new ArrayList<>();
        PlayerPartyStore party = of(p);
        for (int i = 0; i < 6; i++) if (party.get(i) != null) out.add(party.get(i));
        return out;
    }

    /** Un spectateur ou un joueur sans Pokémon ne combat pas. */
    public static boolean canFight(ServerPlayer p) {
        return !p.isSpectator() && !list(p).isEmpty();
    }

    public static boolean inBattle(ServerPlayer p) {
        return BattleRegistry.getBattleByParticipatingPlayer(p) != null;
    }

    public static void heal(ServerPlayer p) {
        of(p).heal();
    }

    /** Équipe et PC au même niveau (stade final). */
    public static void setLevel(ServerPlayer p, int level) {
        for (Pokemon pk : list(p)) pk.setLevel(level);
        for (Pokemon pk : Cobblemon.INSTANCE.getStorage().getPC(p)) if (pk != null) pk.setLevel(level);
    }

    /** Légendaires de la partie en cours détenus par ce joueur, équipe et PC compris. */
    public static List<Pokemon> legends(ServerPlayer p) {
        List<Pokemon> out = new ArrayList<>();
        for (Pokemon pk : list(p)) if (Legends.isFromThisGame(pk)) out.add(pk);
        for (Pokemon pk : Cobblemon.INSTANCE.getStorage().getPC(p)) if (pk != null && Legends.isFromThisGame(pk)) out.add(pk);
        return out;
    }

    /** Le joueur vole sur le dos d'un Pokémon. */
    public static boolean flying(ServerPlayer p) {
        return p.getVehicle() instanceof PokemonEntity mount && !mount.onGround() && !mount.isInWater()
                && p.level().getBlockState(mount.blockPosition().below(3)).isAir();
    }
}
