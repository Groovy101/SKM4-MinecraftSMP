package dev.skm4.props.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.props.PropKind;
import dev.skm4.props.Props;
import dev.skm4.props.SKM4Props;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Pointing at a hidden prop has to look like pointing at a block: the black outline, and no attack marker. */
@EventBusSubscriber(modid = SKM4Props.MODID, value = Dist.CLIENT)
public final class PropAim {
    private static final VoxelShape CHEST = Blocks.CHEST.defaultBlockState().getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    private static Entity kept;

    private PropAim() {
    }

    /** The hidden player whose block is under the crosshair, from as far away as a block can be reached. */
    public static AbstractClientPlayer at(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (Props.CLIENT.isEmpty() || mc.player == null || mc.level == null || mc.getCameraEntity() != mc.player) {
            return null;
        }
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 end = eye.add(mc.player.getViewVector(partial).scale(mc.player.blockInteractionRange()));
        AbstractClientPlayer found = null;
        double best = Double.MAX_VALUE;
        HitResult hit = mc.hitResult;
        if (hit != null && hit.getType() != HitResult.Type.MISS && !(mc.crosshairPickEntity instanceof Player p && Props.hidden(p))) {
            best = hit.getLocation().distanceToSqr(eye);
        }
        for (AbstractClientPlayer p : mc.level.players()) {
            if (p != mc.player && !p.isInvisible() && !p.isSpectator() && Props.hidden(p)) {
                Vec3 to = shape(p).bounds().move(p.getPosition(partial).subtract(0.5, 0, 0.5)).clip(eye, end).orElse(null);
                if (to != null && to.distanceToSqr(eye) < best) {
                    best = to.distanceToSqr(eye);
                    found = p;
                }
            }
        }
        return found;
    }

    private static VoxelShape shape(Player p) {
        return Props.of(p) == PropKind.CHEST ? CHEST : Shapes.block();
    }

    @SubscribeEvent
    public static void outline(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || Props.CLIENT.isEmpty() || mc.options.hideGui
            || mc.player == null || !mc.player.mayBuild()) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        AbstractClientPlayer p = at(partial);
        if (p != null) {
            Vec3 at = p.getPosition(partial).subtract(0.5, 0, 0.5).subtract(event.getCamera().getPosition());
            var buffers = mc.renderBuffers().bufferSource();
            LevelRenderer.renderVoxelShape(new PoseStack(), buffers.getBuffer(RenderType.lines()), shape(p), at.x, at.y, at.z, 0F, 0F, 0F, 0.4F, true);
            buffers.endBatch(RenderType.lines());
        }
    }

    /** The crosshair shows a sword when it is on something alive. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void crosshair(RenderGuiLayerEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getName().equals(VanillaGuiLayers.CROSSHAIR) && mc.crosshairPickEntity instanceof Player p && Props.hidden(p)) {
            kept = p;
            mc.crosshairPickEntity = null;
        }
    }

    @SubscribeEvent
    public static void crosshairDone(RenderGuiLayerEvent.Post event) {
        if (kept != null && event.getName().equals(VanillaGuiLayers.CROSSHAIR)) {
            Minecraft.getInstance().crosshairPickEntity = kept;
            kept = null;
        }
    }
}
