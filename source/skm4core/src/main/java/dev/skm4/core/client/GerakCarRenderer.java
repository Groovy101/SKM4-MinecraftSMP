package dev.skm4.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.ride.GerakCar;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** The Gerak car with its driver at the wheel: tilts with the ground, wheels turn, doors swing open. */
public class GerakCarRenderer extends EntityRenderer<GerakCar> {
    static final ResourceLocation CAR = SKM4Core.id("npc/gerak_car.json");
    static final ResourceLocation CAR_TEXTURE = SKM4Core.id("textures/entity/gerak_car.png");
    static final ResourceLocation DRIVER = SKM4Core.id("npc/gerak_driver.json");
    static final ResourceLocation DRIVER_TEXTURE = SKM4Core.id("textures/entity/gerak_driver.png");
    private static final String[] WHEELS = {"wheel_front_right", "wheel_front_left", "wheel_rear_right", "wheel_rear_left"};
    /** Villager size, like the Hahamove rider. */
    private static final float DRIVER_SCALE = 0.9375F;

    static final ResourceLocation GLASS = SKM4Core.id("npc/gerak_car_glass.json");
    /** Vanilla tinted glass, tiled one texel per model pixel (the glass model's UVs run past 1 on purpose). */
    static final ResourceLocation GLASS_TEXTURE = ResourceLocation.withDefaultNamespace("textures/block/tinted_glass.png");
    /** The dashboard screen's picture (see DashCam for where it sits). */
    static final ResourceLocation SCREEN_TEXTURE = SKM4Core.id("textures/entity/gerak_screen.png");
    private static final String[] DOORS = {"door_front_right", "door_front_left", "door_rear_right", "door_rear_left"};
    private static final String[] GLASS_DOORS = {"glass_door_front_right", "glass_door_front_left", "glass_door_rear_right", "glass_door_rear_left"};
    /** GerakCar.DOORS bit order: front left, rear left, rear right, front right. */
    private static final String[] DOOR_ORDER = {"door_front_left", "door_rear_left", "door_rear_right", "door_front_right"};

    private final NpcModel<Entity> car, driver;
    /** Null if the glass model isn't there. */
    private final NpcModel<Entity> glass;

    public GerakCarRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.car = new NpcModel<>(context.getResourceManager(), CAR);
        this.driver = new NpcModel<>(context.getResourceManager(), DRIVER);
        NpcModel<Entity> g = null;
        try {
            g = new NpcModel<>(context.getResourceManager(), GLASS);
        } catch (RuntimeException e) {
            SKM4Core.LOG.warn("[SKM4] No Gerak car glass model: {}", e.getMessage());
        }
        this.glass = g;
        this.shadowRadius = 1.4F;
        this.shadowStrength = 0.8F;
        // Seated at the wheel: legs forward, hands on the wheel.
        driver.part("arms_crossed").visible = false;
        driver.part("arm_right").visible = true;
        driver.part("arm_left").visible = true;
        driver.part("leg_right").turnX = 90;
        driver.part("leg_left").turnX = 90;
        driver.part("arm_right").turnX = 78;
        driver.part("arm_left").turnX = 78;
        driver.part("arm_right").turnZ = -8;
        driver.part("arm_left").turnZ = 8;
    }

    @Override
    public void render(GerakCar entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        float y = Mth.rotLerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
        pose.mulPose(Axis.YP.rotationDegrees(180 - y));
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        float wheel = Mth.lerp(partialTicks, entity.wheelTurnO, entity.wheelTurn);
        for (String w : WHEELS) car.part(w).turnX = -wheel;
        // Each door on its own (GerakCar.DOORS bit order): front left, rear left, rear right, front right.
        for (int i = 0; i < 4; i++) {
            float open = Mth.lerp(partialTicks, entity.doorOpenO[i], entity.doorOpen[i]);
            open = open * open * (3 - 2 * open);
            car.part(DOOR_ORDER[i]).turnY = (i < 2 ? -70 : 70) * open;
        }

        screen(pose, buffers, light);

        // The driver, in Blockbench pixels like the car (the car's own transform below maps pixels straight to blocks).
        pose.pushPose();
        float[] d = GerakCar.DRIVER;
        pose.translate(d[0] / 16F, (d[1] - 12 * DRIVER_SCALE) / 16F, d[2] / 16F);
        pose.scale(DRIVER_SCALE, DRIVER_SCALE, DRIVER_SCALE);
        // Looks around a little while it waits.
        float look = entity.phase() == GerakCar.Phase.WAITING ? Mth.sin((entity.tickCount + partialTicks) * 0.03F) * 25 : 0;
        driver.part("head").turnY = look;
        pose.scale(-1, -1, 1);
        pose.translate(0, -1.5, 0);
        driver.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(DRIVER_TEXTURE)), light, OverlayTexture.NO_OVERLAY, -1);
        pose.popPose();

        pose.scale(-1, -1, 1);
        pose.translate(0, -1.5, 0);
        car.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(CAR_TEXTURE)), light, OverlayTexture.NO_OVERLAY, -1);
        if (glass != null) {
            // Door glass swings with its door.
            for (int i = 0; i < DOORS.length; i++) {
                NpcModel.Part pane = glass.part(GLASS_DOORS[i]);
                if (pane != null) pane.turnY = car.part(DOORS[i]).turnY;
            }
            glass.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(GLASS_TEXTURE)), light, OverlayTexture.NO_OVERLAY, -1);
        }
        pose.popPose();
        super.render(entity, yaw, partialTicks, pose, buffers, light);
    }

    /** The dashboard screen: a black box standing on the dash, its picture lit by itself. Model pixels, like the driver. */
    private static void screen(PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(DashCam.SX / 16F, DashCam.SY / 16F, DashCam.SZ / 16F);
        pose.mulPose(Axis.XP.rotationDegrees(DashCam.TILT));
        float w = DashCam.W / 32F, h = DashCam.H / 16F, d = DashCam.DEPTH / 16F, f = 0.0004F;
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(SCREEN_TEXTURE));
        int lit = LightTexture.FULL_BRIGHT;
        // The picture, facing the cabin (+Z): texture top left at the screen's top left as seen from the seats.
        vertex(vc, p, -w, h, f, 0, 0, lit, 0, 0, 1);
        vertex(vc, p, -w, 0, f, 0, 1, lit, 0, 0, 1);
        vertex(vc, p, w, 0, f, 1, 1, lit, 0, 0, 1);
        vertex(vc, p, w, h, f, 1, 0, lit, 0, 0, 1);
        // The housing, one black texel of the bezel.
        float u = 0.5F / 138, v = 0.5F / 84;
        float[][] faces = {
                {-w, 0, -d, w, 0, -d, w, h, -d, -w, h, -d, 0, 0, -1},
                {-w, h, -d, w, h, -d, w, h, 0, -w, h, 0, 0, 1, 0},
                {-w, 0, 0, w, 0, 0, w, 0, -d, -w, 0, -d, 0, -1, 0},
                {-w, 0, -d, -w, 0, 0, -w, h, 0, -w, h, -d, -1, 0, 0},
                {w, 0, 0, w, 0, -d, w, h, -d, w, h, 0, 1, 0, 0}};
        for (float[] q : faces)
            for (int i = 0; i < 4; i++) vertex(vc, p, q[i * 3], q[i * 3 + 1], q[i * 3 + 2], u, v, light, q[12], q[13], q[14]);
        pose.popPose();
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int light, float nx, float ny, float nz) {
        vc.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public ResourceLocation getTextureLocation(GerakCar entity) {
        return CAR_TEXTURE;
    }
}
