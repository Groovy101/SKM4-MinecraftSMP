package dev.skm4.portal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Puts the real player's model where the scene wants it. It keeps its skin, armour and whatever it holds. */
public final class Figure {
    private Figure() {}

    /** Where the game draws the player: beside their real place. The shadow goes along. */
    public static Vec3 beside(Show s, Entity e, float partial) { return s.offset(s.pose(), e, partial).multiply(1, 0, 1); }

    /** Only what has come through already. x y z: where the game draws the player now. */
    public static Clip clip(Show s, Entity e, float partial, PoseStack ps, MultiBufferSource in, double x, double y, double z) {
        if (s.t > s.act.free) return null;
        Vec3 way = s.theme.falls() ? new Vec3(0, -1, 0) : s.out;
        Vec3 at = (s.theme.falls() ? s.site.land().add(0, s.site.tall(), 0) : s.site.gate().add(s.out.scale(s.theme == dev.skm4.portal.Theme.DEEP ? 0.3 : 0))).subtract(e.getPosition(partial)).add(x, y, z);
        return new Clip(in, ps, at.toVector3f(), way.toVector3f());
    }

    /** Instead of the game's own turning of the body. scale: the player's size, which is already on the pose. */
    public static void turn(Show s, Entity e, PoseStack ps, float partial, float scale) {
        Pose p = s.pose();
        ps.translate(0, s.offset(p, e, partial).y / scale, 0);
        ps.mulPose(Axis.YP.rotationDegrees(-s.site.yaw()));
        ps.mulPose(p.body());
        ps.mulPose(Axis.YP.rotationDegrees(180));
    }

    public static void act(Show s, PlayerModel<?> m) { s.pose().put(m, 1); }

    public static void straighten(PlayerModel<?> m) { Pose.straighten(m); }
}
