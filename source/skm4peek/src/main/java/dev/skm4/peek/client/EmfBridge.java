package dev.skm4.peek.client;

import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.parts.EMFModelPart;

/** Only loaded when Entity Model Features is there. Resource packs such as Detailed Animations move arms and head after every other mod had its turn. */
final class EmfBridge extends EMFAnimationApi.EMFAnimationHook {
    static void start() throws Exception {
        EMFAnimationApi.registerAnimationHook(new EmfBridge());
    }

    @Override
    public void onAnimationEnd(AnimationContext context, boolean cancelled) {
        Poser.again(part -> part instanceof EMFModelPart p && p.getRoot() == context.animatingModelRoot());
    }
}
