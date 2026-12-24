package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import java.util.function.Function;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

/** Resource packs such as Detailed Animations move arms and heads through Entity Model Features, after every other mod. The cast has rehearsed with the game's own models. */
final class PackModels {
    private PackModels() {}

    static void keepOut() {
        if (!ModList.get().isLoaded("entity_model_features")) return;
        try {
            Function<Object, Boolean> cast = e -> e instanceof Entity x && Cast.onCamera(x);
            Class.forName("traben.entity_model_features.EMFAnimationApi").getMethod("registerVanillaModelCondition", Function.class).invoke(null, cast);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            SKM4Intro.LOG.info("[SKM4 Intro] Entity Model Features could not be asked: {}", e.toString());
        }
    }
}
