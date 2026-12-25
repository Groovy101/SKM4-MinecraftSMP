package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.common.NeoForge;

/** What the whole body of an actor or animal does, on top of its pose: squash and stretch, falling over, somersaults. Nobody outside the film has one. */
public final class Warp {
    /** Something that is not an item, drawn in a hand. The pose is the same as for an item there. */
    public interface Prop { void draw(PoseStack pose, MultiBufferSource buffers, int light); }

    /** Animals only: an actor carries its own. */
    private static final Map<Entity, Warp> ALL = new WeakHashMap<>();

    float wide = 1, tall = 1, pitch, roll, spin, middle;
    Prop right, left, back;
    /** Where the hands were when the actor was drawn last, in the world. */
    private Vec3 rightHand = Vec3.ZERO, leftHand = Vec3.ZERO;
    private boolean away;
    /** See Joints. */
    final org.joml.Matrix4f[] grips = new org.joml.Matrix4f[2];
    /** The blade in the right hand: its middle and its tip, and where both were before, with the time. */
    private Vec3 middleOf = Vec3.ZERO, tip = Vec3.ZERO;
    private record Cut(float t, Vec3 a, Vec3 b) {}
    private final java.util.ArrayDeque<Cut> cuts = new java.util.ArrayDeque<>();

    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderLivingEvent.Pre<?, ?> e) -> before(e));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderLivingEvent.Post<?, ?> e) -> after(e));
    }

    Warp() {}

    public static Warp of(Entity e) { return e instanceof Actor a ? a.warp : ALL.computeIfAbsent(e, x -> new Warp()); }

    private static Warp known(Entity e) { return !Cast.onCamera(e) ? null : e instanceof Actor a ? a.warp : ALL.get(e); }

    /** Back to normal. For actors put() does this. */
    public Warp reset() {
        wide = tall = 1;
        pitch = roll = spin = middle = 0;
        right = left = back = null;
        away = false;
        return this;
    }

    /** tall 1.2: stretched by a fifth, and as much thinner that the body keeps its volume. */
    public Warp squash(float tall) { return scale(1 / Mth.sqrt(Math.max(0.05F, tall)), tall); }

    public Warp scale(float wide, float tall) { this.wide = wide; this.tall = tall; return this; }

    /** Degrees. pitch: forward, roll: to its own right, spin: around its own axis. middle: how high above the feet the body turns (0: tips over the feet, 0.9: somersault). */
    public Warp turn(float pitch, float roll, float spin, float middle) { this.pitch = pitch; this.roll = roll; this.spin = spin; this.middle = middle; return this; }

    /** Not in this picture. */
    public static void away(Entity e) {
        of(e).reset().away = true;
        // Deep below the world, so that no shadow stays behind either.
        Cast.put(e, new Vec3(e.getX(), e.level().getMinBuildHeight() - 40, e.getZ()), 0, 0, 0, 0);
    }

    private static void before(RenderLivingEvent.Pre<?, ?> e) {
        Warp w = known(e.getEntity());
        if (w == null) return;
        if (w.away) { e.setCanceled(true); return; }
        PoseStack p = e.getPoseStack();
        // Taken back in after(), because the shadow is drawn with the same pose later and has to stay flat on the ground.
        p.pushPose();
        float yaw = e.getEntity().yBodyRot;
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.translate(0, w.middle, 0);
        p.mulPose(Axis.YP.rotationDegrees(-w.spin));
        p.mulPose(Axis.ZP.rotationDegrees(w.roll));
        p.mulPose(Axis.XP.rotationDegrees(w.pitch));
        p.translate(0, -w.middle, 0);
        p.scale(w.wide, w.tall, w.wide);
        p.mulPose(Axis.YP.rotationDegrees(yaw));
    }

    private static void after(RenderLivingEvent.Post<?, ?> e) {
        LivingEntity who = e.getEntity();
        Warp w = known(who);
        if (w == null || w.away) return;
        // A stack of its own: this happens inside the game's drawing of people, and an error half way must not leave anything behind there.
        PoseStack p = new PoseStack();
        p.mulPose(e.getPoseStack().last().pose());
        e.getPoseStack().popPose();
        if (e.getRenderer().getModel() instanceof PlayerModel<?> m) try {
            hand(w.right, HumanoidArm.RIGHT, m, who, p, e.getMultiBufferSource(), e.getPackedLight());
            hand(w.left, HumanoidArm.LEFT, m, who, p, e.getMultiBufferSource(), e.getPackedLight());
            if (who instanceof Actor) {
                w.rightHand = fist(HumanoidArm.RIGHT, m, who, p);
                w.leftHand = fist(HumanoidArm.LEFT, m, who, p);
                w.blade(m, who, p);
            }
            if (w.back != null) {
                p.pushPose();
                stand(who, p);
                m.body.translateAndRotate(p);
                w.back.draw(p, e.getMultiBufferSource(), e.getPackedLight());
                p.popPose();
            }
        } catch (RuntimeException | LinkageError x) {
            Intro.broken("Something in a hand or on a back", x);
        }
    }

    public Vec3 hand(boolean right) { return right ? rightHand : leftHand; }

    private static Vec3 fist(HumanoidArm arm, PlayerModel<?> m, LivingEntity who, PoseStack p) {
        p.pushPose();
        stand(who, p);
        m.translateToHand(arm, p);
        var at = p.last().pose().transformPosition(new org.joml.Vector3f(arm == HumanoidArm.LEFT ? 0.03F : -0.03F, 0.58F, 0));
        p.popPose();
        return new Vec3(at).add(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    /** The way the game takes to a sword in the right hand: its picture goes from one corner to the other. */
    private void blade(PlayerModel<?> m, LivingEntity who, PoseStack p) {
        p.pushPose();
        stand(who, p);
        m.translateToHand(HumanoidArm.RIGHT, p);
        p.mulPose(Axis.XP.rotationDegrees(-90));
        p.mulPose(Axis.YP.rotationDegrees(180));
        p.translate(1 / 16F, 0.125F, -0.625F);
        p.translate(0, 4 / 16F, 0.5F / 16);
        p.mulPose(Axis.YP.rotationDegrees(-90));
        p.mulPose(Axis.ZP.rotationDegrees(55));
        p.scale(0.85F, 0.85F, 0.85F);
        Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        middleOf = new Vec3(p.last().pose().transformPosition(new org.joml.Vector3f(0.02F, 0.02F, 0))).add(cam);
        tip = new Vec3(p.last().pose().transformPosition(new org.joml.Vector3f(0.5F, 0.5F, 0))).add(cam);
        p.popPose();
    }

    void trail(WorldDraw w, float t, int rgb, float strong) {
        if (w.solid()) return;
        final float keep = 0.16F;
        if (!cuts.isEmpty() && (cuts.getLast().t > t || t - cuts.getLast().t > 0.12F)) cuts.clear();
        if (cuts.isEmpty() || cuts.getLast().t < t) cuts.add(new Cut(t, middleOf, tip));
        while (cuts.size() > 1 && t - cuts.getFirst().t > keep) cuts.removeFirst();
        Cut last = null;
        for (Cut c : cuts) {
            if (last != null) {
                // Slow movements leave nothing behind.
                float fast = Ease.span((float) (c.b.distanceTo(last.b) / Math.max(0.001F, c.t - last.t)), 5, 16);
                float a = strong * fast * (1 - (t - last.t) / keep), b = strong * fast * (1 - (t - c.t) / keep);
                Fx.sheet(w, rgb, last.a, 0.1F * Math.max(0, a), last.b, Math.max(0, a), c.b, Math.max(0, b), c.a, 0.1F * Math.max(0, b));
            }
            last = c;
        }
    }

    /** From the feet to where the game measures its model from: upside down, from the neck. */
    private static void stand(LivingEntity who, PoseStack p) {
        p.mulPose(Axis.YP.rotationDegrees(180 - who.yBodyRot));
        p.scale(-0.9375F, -0.9375F, 0.9375F);
        p.translate(0, -1.501F, 0);
    }

    /** The same way to the hand that the game takes for items. */
    private static void hand(Prop prop, HumanoidArm arm, PlayerModel<?> m, LivingEntity who, PoseStack p, MultiBufferSource buffers, int light) {
        if (prop == null) return;
        p.pushPose();
        stand(who, p);
        m.translateToHand(arm, p);
        p.mulPose(Axis.XP.rotationDegrees(-90));
        p.mulPose(Axis.YP.rotationDegrees(180));
        p.translate((arm == HumanoidArm.LEFT ? -1 : 1) / 16F, 0.125F, -0.625F);
        prop.draw(p, buffers, light);
        p.popPose();
    }
}
