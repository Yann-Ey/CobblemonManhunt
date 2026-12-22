package io.github.yanney.cobblemonmanhunt.game;

import com.cobblemon.mod.common.item.PokemonItem;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonmanhunt.config.ManhuntConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.UUID;

/**
 * Le chassé a gagné un duel : il choisit un Pokémon du chasseur battu, dans un coffre à l'écran.
 * S'il ferme ou attend trop, le meilleur est pris tout seul (un légendaire de la partie d'abord).
 */
public final class StealMenu {
    /** Pause avant l'ouverture : l'écran de combat doit être fermé. */
    private static final int OPEN_DELAY = 3;

    private static UUID thief, victim;
    private static int left = -1;
    private static int openIn = -1;

    private StealMenu() {}

    public static boolean pending() {
        return left >= 0;
    }

    public static void reset() {
        thief = null;
        victim = null;
        left = -1;
        openIn = -1;
    }

    static void offer(ServerPlayer prey, ServerPlayer hunter) {
        thief = prey.getUUID();
        victim = hunter.getUUID();
        openIn = OPEN_DELAY;
        left = OPEN_DELAY + ManhuntConfig.get().hunt.stealChoiceSeconds;
    }

    static void second(MinecraftServer server) {
        if (left < 0) return;
        ServerPlayer prey = server.getPlayerList().getPlayer(thief);
        ServerPlayer h = server.getPlayerList().getPlayer(victim);
        if (prey == null || h == null) {
            reset();
            return;
        }
        if (Parties.list(h).size() < 2) {
            // Son seul Pokémon : il le garde, sinon il ne pourrait plus jouer.
            Show.notice(h, Say.t("notice.last_one"), Say.t("steal.last_one", h.getDisplayName()).copy().withStyle(ChatFormatting.GRAY));
            reset();
            ChaseBattles.sendBack(h);
            return;
        }
        if (openIn > 0 && --openIn == 0) open(prey, h);
        if (--left <= 0) take(prey, h, ChaseBattles.best(h));
    }

    private static void open(ServerPlayer prey, ServerPlayer h) {
        List<Pokemon> team = Parties.list(h);
        SimpleContainer box = new SimpleContainer(9);
        for (int i = 0; i < team.size(); i++) {
            Pokemon pk = team.get(i);
            ItemStack icon = PokemonItem.from(pk);
            boolean legend = Legends.isFromThisGame(pk);
            icon.set(DataComponents.CUSTOM_NAME, pk.getDisplayName(false).copy()
                    .withStyle(s -> s.withItalic(false).withColor(legend ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.WHITE)));
            icon.set(DataComponents.LORE, new ItemLore(List.of(Say.t("steal.level", pk.getLevel()).copy()
                    .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY)))));
            box.setItem(i + 1, icon);
        }
        List<UUID> ids = team.stream().map(Pokemon::getUuid).toList();
        prey.openMenu(new SimpleMenuProvider((id, inv, p) -> new Menu(id, inv, box, ids),
                Say.t("steal.menu", h.getDisplayName())));
    }

    /** Prend ce Pokémon et règle la suite. */
    static void take(ServerPlayer prey, ServerPlayer h, Pokemon pk) {
        reset();
        if (prey.containerMenu instanceof Menu) prey.closeContainer();
        if (pk != null && Parties.of(h).remove(pk)) {
            Component name = pk.getDisplayName(false).copy();
            pk.heal();
            Parties.of(prey).add(pk);
            GameStats.stolen(prey);
            Show.notice(prey, Say.t("notice.stolen", name, h.getGameProfile().getName()).copy().withStyle(ChatFormatting.LIGHT_PURPLE),
                    Say.t("steal.done", prey.getDisplayName(), name, h.getDisplayName()).copy().withStyle(ChatFormatting.LIGHT_PURPLE));
            Say.sound(prey, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2f);
        }
        ChaseBattles.sendBack(h);
    }

    /** Coffre en lecture seule : un clic choisit. */
    private static final class Menu extends ChestMenu {
        private final List<UUID> ids;

        Menu(int id, Inventory inv, SimpleContainer box, List<UUID> ids) {
            super(MenuType.GENERIC_9x1, id, inv, box, 1);
            this.ids = ids;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (slot < 1 || slot > ids.size() || !(player instanceof ServerPlayer prey) || !pending()) return;
            ServerPlayer h = prey.getServer().getPlayerList().getPlayer(victim);
            if (h == null) return;
            UUID wanted = ids.get(slot - 1);
            for (Pokemon pk : Parties.list(h)) {
                if (pk.getUuid().equals(wanted)) {
                    take(prey, h, pk);
                    return;
                }
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            // Fermé sans choisir : réglé à la prochaine seconde.
            if (pending() && player.getUUID().equals(thief)) left = 0;
        }
    }
}
