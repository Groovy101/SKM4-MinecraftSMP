package dev.skm4.props.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skm4.props.PropKind;
import dev.skm4.props.Props;
import dev.skm4.props.SKM4Props;
import dev.skm4.props.mixin.EntityRendererInvoker;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;

/**
 * Draws a disguised player instead of the normal player renderer. It has its own copy of the player's body parts, so the
 * other animation mods (Better Combat, playerAnimator, EMF, Not Enough Animations) can't pull them out of the prop.
 *
 * Units are pixels, y is up, the player looks towards -z and +x is their right hand.
 */
@EventBusSubscriber(modid = SKM4Props.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class PropRenderer {
    /** Vanilla draws players a bit smaller than their model. */
    private static final float BODY = 0.9375F;
    private static final float LEG = 12F * BODY;
    /** How far the legs lift the prop off the ground. */
    private static final float LIFT = 7F;
    private static final ResourceLocation LID = ResourceLocation.withDefaultNamespace("block/barrel_top");
    private static final BlockState BARREL = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);

    private static final Map<PlayerSkin.Model, Body> BODIES = new HashMap<>();
    private static ModelPart chestBottom;
    private static ModelPart chestLid;
    private static ModelPart chestLock;

    private PropRenderer() {
    }

    /** Runs again on every resource reload. */
    @SubscribeEvent
    public static void bake(EntityRenderersEvent.AddLayers event) {
        ModelPart chest = event.getEntityModels().bakeLayer(ModelLayers.CHEST);
        chestBottom = chest.getChild("bottom");
        chestLid = chest.getChild("lid");
        chestLock = chest.getChild("lock");
        for (PlayerSkin.Model skin : PlayerSkin.Model.values()) {
            BODIES.put(skin, new Body(skin == PlayerSkin.Model.SLIM));
        }
    }

    private static final class Body {
        final PlayerModel<AbstractClientPlayer> model;

        Body(boolean slim) {
            model = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot(), slim);
        }
    }

    static void render(AbstractClientPlayer p, PropAnim a, PlayerRenderer renderer, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        boolean hidden = Props.hidden(p);
        // The inventory screen turns the player by hand; then the smoothed rotation is not the one to use.
        boolean posed = p.yBodyRot != a.bodySeen;
        float yaw = posed ? p.yBodyRot : Mth.lerp(pt, a.yawOld, a.yaw);
        PropKind kind = a.kind;

        if (!p.isInvisible()) {
            pose.pushPose();
            float size = p.getScale();
            pose.scale(size, size, size);
            if (a.settled && !posed) {
                atRest(p, kind, yaw, pose, buffers);
            } else {
                animated(p, a, pt, yaw, posed, pose, buffers, light);
            }
            pose.popPose();
        }
        if (!hidden) {
            nameTag(p, renderer, pt, pose, buffers, light);
        }
    }

    /** Hiding and not moving: the same picture as the real block. */
    private static void atRest(AbstractClientPlayer p, PropKind kind, float yaw, PoseStack pose, MultiBufferSource buffers) {
        // Blocks are shaded by compass direction, so the model has to be turned, not the picture.
        BlockState state = kind == PropKind.CHEST ? Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.fromYRot(yaw)) : BARREL;
        if (state.getRenderShape() == RenderShape.MODEL) {
            // For chests this is only so with Enhanced Block Entities, which turns the ones in the world into block models too.
            pose.translate(-0.5F, 0F, -0.5F);
            block(p, state, pose, buffers, 0, OverlayTexture.NO_OVERLAY, false);
        } else {
            pose.mulPose(Axis.YP.rotationDegrees(180F - yaw));
            box(p, kind, yaw, true, 0F, pose, buffers, LevelRenderer.getLightColor(p.level(), p.blockPosition()), OverlayTexture.NO_OVERLAY, false);
        }
    }

    private static void animated(AbstractClientPlayer p, PropAnim a, float pt, float yaw, boolean posed, PoseStack pose, MultiBufferSource buffers, int light) {
        PropKind kind = a.kind;
        float legs = Math.max(0F, a.legs.at(pt));
        float arms = Math.max(0F, a.arms.at(pt));
        float head = Math.max(0F, a.head.at(pt));
        float lid = Math.max(0F, a.lid.at(pt));
        float age = p.tickCount + pt;
        boolean riding = p.isPassenger();
        boolean air = !p.onGround() && !riding && !PropClient.flying(p) && !p.isInWater();
        int overlay = LivingEntityRenderer.getOverlayCoords(p, 0F);

        float speed = riding ? 0F : Math.min(1F, p.walkAnimation.speed(pt));
        float phase = p.walkAnimation.position(pt) * 0.6662F;
        if (Props.hidden(p)) {
            // Crouch walking is slow. The feet under the prop are not.
            phase *= 2.2F;
            speed = Math.min(1F, speed * 2.5F);
        }
        float waddle = Mth.sin(phase) * speed;
        float bounce = Math.abs(Mth.cos(phase)) * speed;

        pose.mulPose(Axis.YP.rotationDegrees(180F - yaw));
        if (p.deathTime > 0) {
            float fall = Mth.sqrt(Math.min(1F, (p.deathTime + pt - 1F) / 20F * 1.6F));
            pose.mulPose(Axis.ZP.rotationDegrees(fall * 90F));
        }
        // Swimming and gliding: lie on the front, turning about the middle of the prop.
        float swim = p.isFallFlying() ? 1F : p.isInWater() ? p.getSwimAmount(pt) : 0F;
        if (swim > 0F) {
            pose.translate(0F, 0.5F * swim, 0F);
            pose.mulPose(Axis.XP.rotationDegrees(-80F * swim));
            pose.translate(0F, -0.5F * swim, 0F);
        }

        float lift = (riding ? LEG - 2F : LIFT) * legs;
        float hip = lift + Mth.lerp(Math.min(1F, legs), LEG + 1F, LEG - LIFT);
        if (riding) {
            hip = lift + 3F;
        }

        // Feet. Drawn outside the waddle so they stay on the ground.
        if (legs > 0.02F) {
            Body b = body(p);
            VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(p.getSkin().texture()));
            float swing = 1.1F * speed;
            float kick = air ? 0.45F * Mth.sin(age * 1.3F) : 0F;
            float paddle = p.isInWater() ? 0.5F * Mth.sin(age * 0.6F) : 0F;
            for (int side = 1; side >= -1; side -= 2) {
                boolean right = side == 1;
                ModelPart leg = right ? b.model.rightLeg : b.model.leftLeg;
                float x = riding ? -1.35F : Mth.cos(phase + (right ? 0F : Mth.PI)) * swing + side * (kick + paddle);
                leg.setRotation(x, riding ? side * 0.3F : 0F, 0F);
                part(leg, right ? b.model.rightPants : b.model.leftPants, side * 2F * BODY, hip, 0F, 1F, pose, skin, light, overlay);
            }
        }

        // Everything from here waddles with the prop.
        pose.pushPose();
        pose.translate(0F, (lift + bounce * 1.4F * legs) / 16F, 0F);
        pose.mulPose(Axis.ZP.rotationDegrees(waddle * 6F + a.rattle.at(pt)));
        pose.mulPose(Axis.YP.rotationDegrees(waddle * 5F));
        pose.mulPose(Axis.XP.rotationDegrees(-10F * a.lean.at(pt)));
        // Keeps its volume: what it loses in height it gains in width. Breathes a little when standing about.
        float tall = Mth.clamp(1F + a.squash.at(pt) + (Props.hidden(p) ? 0F : 0.012F * Mth.sin(age * 0.12F)), 0.6F, 1.5F);
        float wide = 1F / Mth.sqrt(tall);
        pose.scale(wide, tall, wide);

        float headYaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(pt, p.yHeadRotO, p.yHeadRot) - yaw), -75F, 75F);
        float headPitch = Mth.lerp(pt, p.xRotO, p.getXRot());
        if (posed) {
            headYaw = Mth.wrapDegrees(p.yHeadRot - yaw);
            headPitch = p.getXRot();
        }
        // The chest is lower, so its owner stands up a bit further: you see the shoulders.
        float neckOut = kind == PropKind.CHEST ? 12.5F : 16F;
        float neck = Mth.lerp(head, kind.rim - 10F, neckOut);
        float flap = bounce * 0.25F;

        if (head > 0.02F) {
            Body b = body(p);
            VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(p.getSkin().texture()));
            float nod = Mth.sin(phase * 2F) * speed * 4F;
            pose.pushPose();
            pose.translate(0F, neck / 16F, 0F);
            pose.pushPose();
            // Shoulders only: the rest of the torso would stick out under the prop.
            pose.scale(1F, Math.max(0.05F, (neck - 1F) / LEG), 1F);
            b.model.body.setRotation(0F, 0F, 0F);
            part(b.model.body, b.model.jacket, 0F, 0F, 0F, 1F, pose, skin, light, overlay);
            pose.popPose();
            pose.mulPose(Axis.YP.rotationDegrees(-headYaw));
            pose.mulPose(Axis.XP.rotationDegrees(-headPitch * 0.8F - nod));
            pose.mulPose(Axis.ZP.rotationDegrees(-waddle * 7F));
            b.model.head.setRotation(0F, 0F, 0F);
            part(b.model.head, b.model.hat, 0F, 0F, 0F, 1F, pose, skin, light, overlay);
            pose.popPose();
        }

        if (arms > 0.05F && !riding || arms > 0.05F && !p.getMainHandItem().isEmpty()) {
            arm(p, HumanoidArm.RIGHT, kind, arms, phase, speed, air, age, pt, pose, buffers, light, overlay);
            arm(p, HumanoidArm.LEFT, kind, arms, phase, speed, air, age, pt, pose, buffers, light, overlay);
        }

        if (kind == PropKind.CHEST) {
            // The lid swings clear of the head, and claps when running, landing or being knocked on.
            float open = Mth.clamp(head * 0.86F - flap + lid * 0.05F, 0F, 1.05F);
            box(p, kind, yaw, false, open, pose, buffers, light, overlay, posed);
        } else {
            box(p, kind, yaw, false, 0F, pose, buffers, light, overlay, posed);
            barrelLid(head, neck, headYaw, headPitch, waddle, lid + bounce * 1.2F * head, pose, buffers, light);
        }
        pose.popPose();
    }

    private static Body body(AbstractClientPlayer p) {
        return BODIES.get(p.getSkin().model());
    }

    /** Draws a skin part and its outer layer with its joint at the given place. */
    private static void part(ModelPart part, ModelPart outer, float x, float y, float z, float length, PoseStack pose, VertexConsumer out, int light, int overlay) {
        pose.pushPose();
        pose.translate(x / 16F, y / 16F, z / 16F);
        // Player models are upside down and mirrored.
        pose.scale(-BODY, -BODY * length, BODY);
        part.setPos(0F, 0F, 0F);
        part.visible = true;
        part.render(pose, out, light, overlay);
        outer.copyFrom(part);
        outer.visible = true;
        outer.render(pose, out, light, overlay);
        pose.popPose();
    }

    private static void arm(AbstractClientPlayer p, HumanoidArm arm, PropKind kind, float out, float phase, float speed, boolean air, float age, float pt,
                            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean right = arm == HumanoidArm.RIGHT;
        int side = right ? 1 : -1;
        boolean main = p.getMainArm() == arm;
        ItemStack held = main ? p.getMainHandItem() : p.getOffhandItem();
        Body b = body(p);
        ModelPart part = right ? b.model.rightArm : b.model.leftArm;

        // Stubby penguin arms at the sides: swing with the walk, flap in the air and when sprinting.
        float x = Mth.cos(phase + (right ? Mth.PI : 0F)) * speed * 0.9F;
        float z = 0.65F + 0.05F * Mth.sin(age * 0.09F + side);
        if (air || p.isSprinting()) {
            z = 1.45F + 0.45F * Mth.sin(age * 1.4F + side * 0.4F);
            x *= 0.3F;
        }
        if (!held.isEmpty()) {
            x -= 0.35F;
            z *= 0.6F;
        }
        float hit = p.getAttackAnim(pt);
        if (hit > 0F && (p.swingingArm == net.minecraft.world.InteractionHand.MAIN_HAND) == main) {
            x -= Mth.sin(hit * Mth.PI) * 1.9F;
            z *= 1F - 0.6F * Mth.sin(hit * Mth.PI);
        }

        float shoulder = kind == PropKind.CHEST ? 7.5F : 11F;
        float wall = kind == PropKind.CHEST ? 6.5F : 7.5F;
        part.setRotation(x, 0F, side * z);
        VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(p.getSkin().texture()));
        part(part, right ? b.model.rightSleeve : b.model.leftSleeve, side * wall, shoulder, 0F, out, pose, skin, light, overlay);

        if (!held.isEmpty() && out > 0.6F) {
            pose.pushPose();
            pose.translate(side * wall / 16F, shoulder / 16F, 0F);
            pose.scale(-BODY, -BODY, BODY);
            part.translateAndRotate(pose);
            // From ItemInHandLayer.
            pose.mulPose(Axis.XP.rotationDegrees(-90F));
            pose.mulPose(Axis.YP.rotationDegrees(180F));
            pose.translate((right ? 1F : -1F) / 16F, 0.125F, -0.625F);
            Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(p, held,
                right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, !right, pose, buffers, light);
            pose.popPose();
        }
    }

    /** The block itself, standing on the origin. */
    private static void box(AbstractClientPlayer p, PropKind kind, float yaw, boolean closed, float open, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean gui) {
        pose.pushPose();
        if (kind == PropKind.CHEST) {
            // The chest model's front is +z.
            pose.mulPose(Axis.YP.rotationDegrees(180F));
            pose.translate(-0.5F, 0F, -0.5F);
            VertexConsumer out = (christmas() ? Sheets.CHEST_XMAS_LOCATION : Sheets.CHEST_LOCATION).buffer(buffers, RenderType::entityCutout);
            chestLid.xRot = chestLock.xRot = -open * Mth.HALF_PI;
            chestLid.render(pose, out, light, overlay);
            chestLock.render(pose, out, light, overlay);
            chestBottom.render(pose, out, light, overlay);
        } else {
            BlockState state = BARREL.setValue(BarrelBlock.OPEN, !closed);
            if (Props.hidden(p) && !gui) {
                // A barrel looks the same from all four sides, so take the quarter turns back out: then the shading fits
                // the compass, and nothing changes when it comes to rest.
                pose.mulPose(Axis.YP.rotationDegrees(-(180F - Math.round(yaw / 90F) * 90F)));
            }
            pose.translate(-0.5F, 0F, -0.5F);
            block(p, state, pose, buffers, light, overlay, gui || !Props.hidden(p));
        }
        pose.popPose();
    }

    /**
     * Lit like the rest of the player, or like a block in the world (the way falling sand is), so a hiding barrel matches
     * the real ones next to it.
     */
    private static void block(AbstractClientPlayer p, BlockState state, PoseStack pose, MultiBufferSource buffers, int light, int overlay, boolean likeEntity) {
        BlockRenderDispatcher blocks = Minecraft.getInstance().getBlockRenderer();
        if (likeEntity) {
            blocks.renderSingleBlock(state, pose, buffers, light, overlay, ModelData.EMPTY, null);
            return;
        }
        BlockPos pos = p.blockPosition();
        BakedModel model = blocks.getBlockModel(state);
        long seed = state.getSeed(pos);
        for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), ModelData.EMPTY)) {
            blocks.getModelRenderer().tesselateBlock(p.level(), model, state, pos, pose, buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type)),
                false, RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        }
    }

    /** The lid rides on the head like a hat. */
    private static void barrelLid(float head, float neck, float headYaw, float headPitch, float waddle, float gap, PoseStack pose, MultiBufferSource buffers, int light) {
        float on = Mth.clamp(head, 0F, 1F);
        float rest = 14.52F;
        float top = neck + 8.6F * BODY;
        float worn = Mth.clamp((top - rest) / 3F, 0F, 1F);
        pose.pushPose();
        pose.translate(0F, Math.max(rest, neck) / 16F, 0F);
        pose.mulPose(Axis.YP.rotationDegrees(-headYaw * worn));
        pose.mulPose(Axis.XP.rotationDegrees(-headPitch * 0.8F * worn));
        pose.mulPose(Axis.ZP.rotationDegrees((-waddle * 12F - 6F) * worn * on));
        pose.translate(0F, (Math.max(0F, top - Math.max(rest, neck)) + gap) / 16F, 0F);
        TextureAtlasSprite wood = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(LID);
        slab(pose.last(), buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS)), wood, 6F, 1.5F, light);
        pose.popPose();
    }

    /** A flat square box, {@code r} pixels to each side of the middle, textured with the middle of the sprite. */
    private static void slab(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite s, float r, float h, int light) {
        float a = r / 16F;
        float y = h / 16F;
        float lo = 0.5F - a;
        float hi = 0.5F + a;
        float edge = lo + y;
        quad(pose, out, light, 0, 1, 0, s, lo, lo, hi, hi, -a, y, -a, -a, y, a, a, y, a, a, y, -a);
        quad(pose, out, light, 0, -1, 0, s, lo, lo, hi, hi, -a, 0, a, -a, 0, -a, a, 0, -a, a, 0, a);
        quad(pose, out, light, 0, 0, -1, s, lo, lo, hi, edge, a, y, -a, a, 0, -a, -a, 0, -a, -a, y, -a);
        quad(pose, out, light, 0, 0, 1, s, lo, lo, hi, edge, -a, y, a, -a, 0, a, a, 0, a, a, y, a);
        quad(pose, out, light, -1, 0, 0, s, lo, lo, hi, edge, -a, y, -a, -a, 0, -a, -a, 0, a, -a, y, a);
        quad(pose, out, light, 1, 0, 0, s, lo, lo, hi, edge, a, y, a, a, 0, a, a, 0, -a, a, y, -a);
    }

    /** Corners go top left, bottom left, bottom right, top right, seen from outside. */
    private static void quad(PoseStack.Pose pose, VertexConsumer out, int light, float nx, float ny, float nz, TextureAtlasSprite s,
                             float u0, float v0, float u1, float v1, float... c) {
        for (int i = 0; i < 4; i++) {
            out.addVertex(pose, c[i * 3], c[i * 3 + 1], c[i * 3 + 2]).setColor(-1)
                .setUv(s.getU(i < 2 ? u0 : u1), s.getV(i == 0 || i == 3 ? v0 : v1))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }

    /** Whether the chests in the world look like presents right now. */
    private static boolean christmas() {
        BlockState chest = Blocks.CHEST.defaultBlockState();
        if (chest.getRenderShape() == RenderShape.MODEL) {
            // Enhanced Block Entities has its own setting for this, so look at what it draws.
            var quads = Minecraft.getInstance().getBlockRenderer().getBlockModel(chest).getQuads(chest, null, RandomSource.create(0), ModelData.EMPTY, null);
            return !quads.isEmpty() && quads.getFirst().getSprite().contents().name().getPath().contains("christmas");
        }
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.MONTH) == Calendar.DECEMBER && now.get(Calendar.DATE) >= 24 && now.get(Calendar.DATE) <= 26;
    }

    /** The normal renderer would have done this, but it never runs. Fires the event so voice chat icons still work. */
    @SuppressWarnings("unchecked")
    private static void nameTag(AbstractClientPlayer p, PlayerRenderer renderer, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        var invoker = (EntityRendererInvoker<AbstractClientPlayer>) renderer;
        var event = new RenderNameTagEvent(p, p.getDisplayName(), renderer, pose, buffers, light, pt);
        NeoForge.EVENT_BUS.post(event);
        if (event.canRender() == TriState.TRUE || event.canRender() == TriState.DEFAULT && invoker.skm4props$showsName(p)) {
            invoker.skm4props$nameTag(p, event.getContent(), pose, buffers, light, pt);
        }
    }
}
