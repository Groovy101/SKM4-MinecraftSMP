package dev.skm4.portal.client;

import dev.skm4.portal.Site;
import dev.skm4.portal.Theme;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** One traveller's scene, the player's own or somebody else's. */
public final class Show {
    final int who;
    final Theme theme;
    final Site site;
    final boolean brief;
    final Act act;
    final Vec3 out;
    /** t below 0: not started yet, and the figure is still on the other side. */
    float t = -1, late;
    private int cue;
    /** How the door really is, while its picture is open. */
    net.minecraft.world.level.block.state.BlockState[] was;

    Show(int who, Theme theme, boolean brief, Site site, int side) {
        this.brief = brief;
        this.who = who;
        this.theme = theme;
        this.site = site;
        act = Act.of(theme, theme.falls() ? 0 : (float) site.reach(), site.tall(), side, brief);
        out = Vec3.directionFromRotation(0, site.yaw());
    }

    boolean on() { return t >= 0; }

    boolean over() { return t >= act.end; }

    void step(float dt) {
        t += dt;
        while (cue < act.cues.size() && act.cues.get(cue).t() <= t) Fx.play(this, act.cues.get(cue++).what());
        Fx.stream(this, dt);
    }

    Pose pose() { return act.at(t); }

    /** The floor under the figure: the portal's sill first, then the ground in front of it. */
    double floor(Pose p) {
        if (theme.falls()) return site.land().y;
        double k = Shot.smooth((float) ((p.get(Pose.Ch.F) - 0.45) / Math.max(0.4, site.reach() - 0.8)));
        return site.gate().y + (site.land().y - site.gate().y) * k;
    }

    /** The feet, in the world. */
    Vec3 feet(Pose p) {
        double f = p.get(Pose.Ch.F) - (theme.falls() ? 0 : site.reach());
        Vec3 at = site.land();
        return new Vec3(at.x + out.x * f, floor(p) + p.get(Pose.Ch.U), at.z + out.z * f);
    }

    /** How far the figure is from the entity it belongs to. */
    Vec3 offset(Pose p, Entity e, float partial) { return feet(p).subtract(e.getPosition(partial)); }

    /** A point of the figure's body, in the world: part as in Pose.BOXES, x y z in sixteenths. */
    Vec3 spot(Pose p, int part, float x, float y, float z) {
        var m = new org.joml.Matrix4f().rotateY(-Pose.rad(site.yaw())).mul(p.body());
        var v = p.part(part, m).transformPosition(new org.joml.Vector3f(x, y, z));
        return feet(p).add(v.x, v.y, v.z);
    }
}
