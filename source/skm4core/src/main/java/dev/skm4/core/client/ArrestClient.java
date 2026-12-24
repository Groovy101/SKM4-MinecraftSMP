package dev.skm4.core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.net.SkmNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * What an arrest looks like: hands up, then cuffed hands behind the back, then walking behind Pak Suharto, then a fade
 * to black on the arrested player's own screen. Everybody near sees the poses and the cuffs.
 */
public final class ArrestClient {
    /** Same order as JailManager.Phase. */
    static final int NONE = 0, HANDS_UP = 1, CUFFED = 2, LED = 3, FADE = 4;
    private static final long FADE_MS = 900;
    private static final ResourceLocation IRON = ResourceLocation.withDefaultNamespace("textures/block/iron_block.png");

    private record State(int phase, int leader) {}

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static long fadeInAt, fadeOutAt;

    private ArrestClient() {}

    public static void handle(SkmNetwork.ArrestState packet) {
        boolean self = Minecraft.getInstance().player != null && packet.player().equals(Minecraft.getInstance().player.getUUID());
        int before = phase(packet.player());
        if (packet.phase() == NONE) STATES.remove(packet.player());
        else STATES.put(packet.player(), new State(packet.phase(), packet.leader()));
        if (!self) return;
        if (packet.phase() == FADE) fadeInAt = Util.getMillis();
        else if (before == FADE) fadeOutAt = Util.getMillis();
    }

    static int phase(UUID player) {
        State s = STATES.get(player);
        return s == null ? NONE : s.phase();
    }

    private static int ownPhase() {
        LocalPlayer me = Minecraft.getInstance().player;
        return me == null ? NONE : phase(me.getUUID());
    }

    /** Called by the player model after its own animation. Also moves the sleeves with the arms. */
    public static void pose(PlayerModel<?> model, LivingEntity entity) {
        int phase = phase(entity.getUUID());
        if (phase == NONE) return;
        ModelPart right = model.rightArm, left = model.leftArm;
        right.yRot = left.yRot = 0;
        if (phase == HANDS_UP) {
            right.xRot = left.xRot = (float) Math.PI;
            right.zRot = 0.15F;
            left.zRot = -0.15F;
        } else {
            // Behind the back, wrists together.
            right.xRot = left.xRot = 0.6F;
            right.zRot = -0.45F;
            left.zRot = 0.45F;
        }
        model.rightSleeve.copyFrom(right);
        model.leftSleeve.copyFrom(left);
    }

    /** Hands behind the back can't hold anything up. */
    public static boolean hidesHeldItems(LivingEntity entity) {
        return phase(entity.getUUID()) != NONE;
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT)
    public static final class Game {
        private Game() {}

        @SubscribeEvent
        public static void input(MovementInputUpdateEvent event) {
            int phase = phase(event.getEntity().getUUID());
            if (phase == NONE) return;
            Input in = event.getInput();
            in.forwardImpulse = in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
            event.getEntity().setSprinting(false);
            if (phase != LED || !(event.getEntity().level().getEntity(STATES.get(event.getEntity().getUUID()).leader()) instanceof Entity leader)) return;
            // Walk behind him.
            Vec3 to = leader.position().subtract(event.getEntity().position());
            double dist = to.horizontalDistance();
            if (dist < 1.8) return;
            // Face him, then walk.
            float want = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90;
            event.getEntity().setYRot(Mth.approachDegrees(event.getEntity().getYRot(), want, 12));
            float speed = (float) Math.min(1, (dist - 1.6) * 0.8), yaw = event.getEntity().getYRot() * Mth.DEG_TO_RAD;
            double dx = to.x / dist, dz = to.z / dist;
            in.leftImpulse = (float) (dx * Mth.cos(yaw) + dz * Mth.sin(yaw)) * speed;
            in.forwardImpulse = (float) (dz * Mth.cos(yaw) - dx * Mth.sin(yaw)) * speed;
            in.jumping = event.getEntity().horizontalCollision;
        }

        @SubscribeEvent
        public static void click(InputEvent.InteractionKeyMappingTriggered event) {
            if (ownPhase() == NONE) return;
            event.setCanceled(true);
            event.setSwingHand(false);
        }

        @SubscribeEvent
        public static void hand(RenderHandEvent event) {
            if (ownPhase() != NONE) event.setCanceled(true);
        }

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
            STATES.clear();
            fadeInAt = fadeOutAt = 0;
        }
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void layers(EntityRenderersEvent.AddLayers event) {
            for (PlayerSkin.Model skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Cuffs(renderer, skin == PlayerSkin.Model.SLIM));
            }
        }

        @SubscribeEvent
        public static void gui(RegisterGuiLayersEvent event) {
            event.registerAboveAll(SKM4Core.id("arrest_fade"), (g, delta) -> {
                long now = Util.getMillis();
                float alpha = ownPhase() == FADE ? Math.min(1, (now - fadeInAt) / (float) FADE_MS)
                        : fadeOutAt > 0 ? 1 - (now - fadeOutAt) / (float) FADE_MS : 0;
                if (alpha <= 0) return;
                RenderSystem.enableBlend();
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), (int) (alpha * 255) << 24);
            });
        }
    }

    /** Iron cuffs on both wrists. */
    private static final class Cuffs extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private final ModelPart right, left;

        Cuffs(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
            super(parent);
            float w = slim ? 3 : 4;
            right = cuff(-(w - 1) - 0.4F, w);
            left = cuff(-1.4F, w);
        }

        private static ModelPart cuff(float x, float armWidth) {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("cuff", CubeListBuilder.create().texOffs(0, 0).addBox(x, 7.6F, -2.4F, armWidth + 0.8F, 1.6F, 4.8F), PartPose.ZERO);
            return LayerDefinition.create(mesh, 16, 16).bakeRoot();
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float swingAmount,
                           float partialTicks, float age, float headYaw, float headPitch) {
            int phase = phase(player.getUUID());
            if (phase == NONE || phase == HANDS_UP || player.isInvisible()) return;
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(IRON));
            int grey = 0xFF9A9A9A;
            for (boolean isRight : new boolean[]{true, false}) {
                pose.pushPose();
                (isRight ? getParentModel().rightArm : getParentModel().leftArm).translateAndRotate(pose);
                (isRight ? right : left).render(pose, out, light, LivingEntityRenderer.getOverlayCoords(player, 0), grey);
                pose.popPose();
            }
        }
    }

    @SuppressWarnings("unused")
    private static final int NO_OVERLAY = OverlayTexture.NO_OVERLAY;
}
