package dev.skm4.core.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.core.SKM4Core;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.OcelotModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * The pack maker and his cat on the credits screen, standing idle.
 *
 * <p>There is no world on the main menu, so nothing here is an entity: the game's own body shapes are built directly and posed by
 * hand. That also keeps animation mods and resource packs (Fresh Animations replaces the cat) from changing them.
 */
final class CreditsCast {
    private static final ResourceLocation PLAYER = texture("credits_player"), PLAYER_BLINK = texture("credits_player_blink"),
            CAT = texture("credits_cat"), CAT_BLINK = texture("credits_cat_blink");
    /** Daylight from the window side and a softer light from the front, in screen directions (Y down, Z to the viewer). */
    private static final Vector3f KEY_LIGHT = new Vector3f(-0.35F, -0.6F, 0.75F).normalize(), FILL_LIGHT = new Vector3f(0.7F, -0.1F, 0.6F).normalize();
    /** Seconds until the two repeat their glances at each other. */
    private static final float LOOP = 14;

    private final ModelPart player, cat;

    CreditsCast() {
        player = LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot();
        player.getChild("ear").visible = false;
        player.getChild("cloak").visible = false;
        MeshDefinition mesh = OcelotModel.createBodyMesh(CubeDeformation.NONE);
        mesh.getRoot().addOrReplaceChild("bell", CubeListBuilder.create().texOffs(56, 24).addBox(-1, 0, -1, 2, 2, 2), PartPose.offset(0, 14.3F, -9.2F));
        cat = LayerDefinition.create(mesh, 64, 32).bakeRoot();
        sit();
    }

    private static ResourceLocation texture(String name) {
        return SKM4Core.id("textures/entity/" + name + ".png");
    }

    /**
     * @param t seconds since the screen opened
     * @param lookX where the cursor is, seen from his head: -1 far left to 1 far right
     * @param lookY the same, -1 up to 1 down
     */
    void drawPlayer(GuiGraphics g, float x, float feet, float blockSize, float t, float lookX, float lookY) {
        float breath = Mth.sin(t * 1.8F), atCat = glance(t, 5.5F, 8.5F);
        ModelPart head = player.getChild("head"), body = player.getChild("body"), right = player.getChild("right_arm"), left = player.getChild("left_arm");
        // the chest rises and the hips stay, so no gap opens above the legs
        float lift = 0.16F * (breath + 1);
        body.y = -lift;
        body.yScale = 1 + lift / 12;
        head.y = -lift;
        right.y = left.y = 2 - lift;
        head.yRot = Mth.lerp(atCat, -lookX * 0.45F + Mth.sin(t * 0.5F) * 0.06F, -0.75F);
        head.xRot = Mth.lerp(atCat, lookY * 0.3F, 0.42F);
        head.zRot = Mth.sin(t * 0.7F) * 0.02F - atCat * 0.06F;
        right.zRot = 0.07F + Mth.cos(t * 1.8F) * 0.035F;
        left.zRot = -right.zRot;
        right.xRot = Mth.sin(t * 1.3F) * 0.05F;
        left.xRot = -right.xRot - atCat * 0.12F;
        follow("hat", head);
        follow("jacket", body);
        follow("right_sleeve", right);
        follow("left_sleeve", left);
        follow("right_pants", player.getChild("right_leg"));
        follow("left_pants", player.getChild("left_leg"));
        draw(g, player, blinks(t, 4.3F, 0.14F) ? PLAYER_BLINK : PLAYER, x, feet, blockSize, -0.2F + Mth.sin(t * 0.6F) * 0.02F);
    }

    private void follow(String layer, ModelPart part) {
        ModelPart over = player.getChild(layer);
        over.copyFrom(part);
    }

    void drawCat(GuiGraphics g, float x, float feet, float blockSize, float t) {
        float atHim = glance(t, 7, 11), swish = 0.75F + Mth.sin(t * 1.5F) * 0.4F;
        ModelPart head = cat.getChild("head"), body = cat.getChild("body"), tail = cat.getChild("tail1"), tip = cat.getChild("tail2");
        body.xScale = 1 + Mth.sin(t * 2.6F) * 0.012F;
        head.yRot = Mth.lerp(atHim, -0.3F + Mth.sin(t * 0.45F) * 0.16F, 0.75F);
        head.xRot = Mth.lerp(atHim, Mth.sin(t * 0.8F) * 0.04F, -0.45F);
        head.zRot = atHim * 0.12F;
        tail.yRot = swish;
        tail.xRot = 1.47F;
        // the tip starts where the first half ends, and lags behind it a little
        float reach = 8 * Mth.sin(tail.xRot);
        tip.x = tail.x + reach * Mth.sin(swish);
        tip.y = tail.y + 8 * Mth.cos(tail.xRot);
        tip.z = tail.z + reach * Mth.cos(swish);
        tip.yRot = swish + 0.35F + Mth.sin(t * 1.5F - 0.9F) * 0.45F;
        tip.xRot = 1.55F + 0.1F * (Mth.sin(t * 1.5F - 0.6F) + 1);
        // a slow blink is how a cat says it likes you
        boolean closed = blinks(t, 5.7F, 0.16F) || t % LOOP > 9 && t % LOOP < 9.7F;
        draw(g, cat, closed ? CAT_BLINK : CAT, x, feet, blockSize, 0.42F);
    }

    /** Close to the sitting pose of the game's cat, but upright enough that the hips rest on the floor. */
    private void sit() {
        pose("body", 6.2F, -6, 0.94F);
        pose("head", 11.7F, -8, 0);
        pose("tail1", 22.3F, 5.5F, 0);
        for (String leg : new String[]{"left_front_leg", "right_front_leg"}) pose(leg, 14.1F, -7, -0.157F);
        for (String leg : new String[]{"left_hind_leg", "right_hind_leg"}) pose(leg, 21, 1, -Mth.HALF_PI);
    }

    private void pose(String name, float y, float z, float xRot) {
        ModelPart part = cat.getChild(name);
        part.y = y;
        part.z = z;
        part.xRot = xRot;
    }

    /** 0 outside the given part of the loop, 1 inside, with a soft turn of 0.6 s on both ends. */
    private static float glance(float t, float from, float to) {
        float now = t % LOOP, in = Mth.clamp(Math.min(now - from, to - now) / 0.6F, 0, 1);
        return in * in * (3 - 2 * in);
    }

    private static boolean blinks(float t, float every, float length) {
        return (t + every / 2) % every < length;
    }

    /** Model space is in blocks with Y down and the feet at 1.5, the same direction as the screen. The models face the viewer. */
    private static void draw(GuiGraphics g, ModelPart root, ResourceLocation texture, float x, float feet, float blockSize, float yaw) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, feet, 150);
        pose.scale(blockSize, blockSize, -blockSize);
        pose.mulPose(Axis.XP.rotation(0.1F));
        pose.mulPose(Axis.YP.rotation(yaw));
        pose.translate(0, -1.501F, 0);
        g.flush();
        RenderSystem.setShaderLights(KEY_LIGHT, FILL_LIGHT);
        root.render(pose, g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(texture)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        g.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
    }
}
