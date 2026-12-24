package dev.skm4.core.client;

import dev.skm4.core.ride.GerakCar;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The Gerak dashboard camera. While a ride window (a DashPanel) is open in a Gerak, the view glides from the rider's eyes
 * to just in front of the car's dashboard screen and the window is drawn exactly over that screen. Closing it glides back.
 * The camera itself is moved by CameraMixin; this holds the state, the geometry and the screen-space rectangle.
 */
public final class DashCam {
    private DashCam() {}

    // The dashboard screen, in car model pixels (front -Z, +X right, ground y 0), shared with GerakCarRenderer.
    // Bottom middle of the screen face; the screen leans back by TILT degrees about X.
    public static final float SX = -1.5F, SY = 15.8F, SZ = -18.9F, TILT = -10F;
    public static final float W = 6.9F, H = 4.2F, DEPTH = 0.5F;
    /** Bezel round the picture, model pixels (4 texels of the 20-per-pixel texture). */
    public static final float BEZEL = 0.2F;
    /** The picture inside the bezel: the ride window fills exactly this. */
    static final float IN_W = W - 2 * BEZEL, IN_H = H - 2 * BEZEL;
    /** Field of view once zoomed in, fixed so the screen always lands in the same place. */
    private static final float FOV = 50F;

    private static float t, tO;
    private static boolean want;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(DashCam::onTick);
        NeoForge.EVENT_BUS.addListener(DashCam::onFov);
        NeoForge.EVENT_BUS.addListener(DashCam::onHand);
        NeoForge.EVENT_BUS.addListener(DashCam::onHud);
    }

    static GerakCar car() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof GerakCar c ? c : null;
    }

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        want = car() != null && mc.screen instanceof DashPanel;
        tO = t;
        t = Mth.approach(t, want ? 1 : 0, want ? 1 / 12F : 1 / 9F);
    }

    /** 0 = normal view, 1 = at the screen, smoothed. */
    static float progress(float partial) {
        if (car() == null) return 0;
        float p = Mth.lerp(partial, tO, t);
        return p * p * (3 - 2 * p);
    }

    /** True once the camera sits at the screen, so the ride window may show. */
    static boolean arrived() {
        return want && t >= 1 && tO >= 1;
    }

    /** True while the dashboard view is in use at all (also on the way in and out). */
    static boolean busy() {
        return car() != null && (t > 0 || tO > 0);
    }

    /** A point of the car model (pixels) in the world. */
    private static Vec3 world(GerakCar car, float partial, float bx, float by, float bz, boolean direction) {
        float yaw = Mth.rotLerp(partial, car.yRotO, car.getYRot());
        float pitch = Mth.lerp(partial, car.xRotO, car.getXRot());
        Vector3f v = new Vector3f(bx / 16F, by / 16F, bz / 16F);
        // Same turns as GerakCarRenderer: YP(180 - yaw), then XP(-pitch).
        new Quaternionf().rotationY((float) Math.toRadians(180 - yaw)).rotateX((float) Math.toRadians(-pitch)).transform(v);
        return direction ? new Vec3(v.x, v.y, v.z) : car.getPosition(partial).add(v.x, v.y, v.z);
    }

    /** How much of the window height the picture fills, kept off the side edges on narrow windows. */
    private static float fill() {
        var win = Minecraft.getInstance().getWindow();
        float aspect = win.getWidth() / (float) Math.max(1, win.getHeight());
        return Math.min(0.8F, 0.92F * aspect / (IN_W / IN_H));
    }

    /** detached: show the player's own body (true), hide it (false), or leave it (null). */
    public record Pose(Vec3 pos, float yaw, float pitch, Boolean detached) {}

    /** Where the camera goes this frame, or null to leave it alone. */
    public static Pose pose(Vec3 pos, float yaw, float pitch, float partial) {
        float s = progress(partial);
        GerakCar car = car();
        if (s <= 0 || car == null) return null;
        float a = (float) Math.toRadians(TILT);
        float mid = H / 2;
        Vec3 centre = world(car, partial, SX, SY + mid * Mth.cos(a), SZ + mid * Mth.sin(a), false);
        Vec3 normal = world(car, partial, 0, -Mth.sin(a), Mth.cos(a), true).normalize();
        double d = (IN_H / 16.0 / 2) / Math.tan(Math.toRadians(FOV / 2)) / fill();
        Vec3 at = centre.add(normal.scale(d));
        Vec3 look = normal.scale(-1);
        float dashYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float dashPitch = (float) Math.toDegrees(Math.asin(-look.y));
        return new Pose(pos.lerp(at, s), Mth.rotLerp(s, yaw, dashYaw), Mth.lerp(s, pitch, dashPitch), s > 0.4F ? Boolean.FALSE : null);
    }

    /** The picture on the GUI once zoomed in: {x, y, w, h} in GUI units. */
    static float[] rect() {
        var win = Minecraft.getInstance().getWindow();
        float gw = win.getGuiScaledWidth(), gh = win.getGuiScaledHeight();
        float h = fill() * gh, w = h * IN_W / IN_H;
        return new float[]{(gw - w) / 2, (gh - h) / 2, w, h};
    }

    private static void onFov(ViewportEvent.ComputeFov e) {
        if (!e.usedConfiguredFov()) return;
        float s = progress((float) e.getPartialTick());
        if (s > 0) e.setFOV(Mth.lerp(s, e.getFOV(), FOV));
    }

    private static void onHand(RenderHandEvent e) {
        if (busy()) e.setCanceled(true);
    }

    private static void onHud(RenderGuiLayerEvent.Pre e) {
        if (busy()) e.setCanceled(true);
    }
}
