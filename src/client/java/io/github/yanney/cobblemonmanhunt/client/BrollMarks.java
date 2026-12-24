package io.github.yanney.cobblemonmanhunt.client;

import io.github.yanney.cobblemonmanhunt.network.NoticePayload;
import io.github.yanney.cobblemonmanhunt.network.ScenePayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.function.BiConsumer;

/** Annonce les grands moments de la partie au mod B-roll, qui les marque pour le montage. Sans lui, il ne se passe rien. */
final class BrollMarks {
    private BrollMarks() {}

    static void scene(ScenePayload scene) {
        switch (scene.kind()) {
            case ScenePayload.SIGN -> {
                switch (key(scene.title())) {
                    // Le défi a son repère juste après, sur l'écran de duel ; « tu restes fidèle » ne se monte pas.
                    case "challenge.cobblemonmanhunt.title", "traitor.cobblemonmanhunt.not_you" -> {}
                    default -> mark(scene.title(), true);
                }
            }
            case ScenePayload.HALL -> mark(scene.title(), true);
            // Il apparaît au loin : le B-roll ne le marquera qu'une fois le joueur devant.
            case ScenePayload.BOSS -> mark(Component.translatable("broll.cobblemonmanhunt.appears", scene.title()), false);
            case ScenePayload.VERSUS -> mark(scene.subtitle(), false);
            default -> {}
        }
    }

    static void notice(NoticePayload notice) {
        switch (key(notice.text())) {
            case "legend.cobblemonmanhunt.fled" -> mark(notice.text(), false);
            case "notice.cobblemonmanhunt.caught" -> {
                // Ses propres captures ont déjà leur repère.
                if (!notice.player().equals(Minecraft.getInstance().getUser().getName())) markPlayer(notice);
            }
            case "notice.cobblemonmanhunt.stolen", "notice.cobblemonmanhunt.escaped", "notice.cobblemonmanhunt.fainted",
                 "notice.cobblemonmanhunt.traitor" -> markPlayer(notice);
            default -> {}
        }
    }

    private static void markPlayer(NoticePayload notice) {
        mark(notice.player() + " " + notice.text().getString(), false);
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    private static void mark(Component name, boolean big) {
        mark(name.getString(), big);
    }

    @SuppressWarnings("unchecked")
    private static void mark(String name, boolean big) {
        if (FabricLoader.getInstance().getObjectShare().get("brollstudio:moment") instanceof BiConsumer<?, ?> moment) {
            ((BiConsumer<String, Boolean>) moment).accept(name, big);
        }
    }
}
