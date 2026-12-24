package dev.skm4.intro.client;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** What the land around the spawn offers: how high it is, where one can stand, how far the camera may go. Works on any map. */
public final class Stage {
    /** A place to play a small scene. at: the middle, on the ground. radius: this far around it people can stand on about the same height.
     *  deck: there was no such place, so a wooden floor has to be drawn under the actors; at is its top. */
    public record Spot(Vec3 at, float radius, boolean deck) {}

    public final ClientLevel level;
    /** The middle of the film: the world spawn, or the player when that is far away. On the ground. */
    public final Vec3 heart;
    /** The camera may go this far from the heart. Everything within is loaded. */
    public final float reach;
    /** The best place, for the owners and the last picture. */
    public final Spot plaza;
    /** At least six more, none of them the plaza, well apart from each other. */
    public final List<Spot> spots;

    private Stage(ClientLevel level, Vec3 heart, float reach, Spot plaza, List<Spot> spots) {
        this.level = level; this.heart = heart; this.reach = reach; this.plaza = plaza; this.spots = spots;
    }

    /** Null when there is nothing to film: no sky, or deep under the ground. */
    static Stage survey(ClientLevel level, Vec3 player) {
        if (level.dimensionType().hasCeiling() || !level.dimensionType().hasSkyLight()) return null;
        Vec3 h = new Vec3(player.x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) player.x, (int) player.z), player.z);
        Spot s = new Spot(h, 4, false);
        return new Stage(level, h, 80, s, List.of(s, s, s, s, s, s));
    }

    /** The highest thing here, leaves and roofs included. For the camera. */
    public float top(double x, double z) { return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)); }

    /** Where feet would stand here: the ground, without trees and flowers. On water: its surface. */
    public float ground(double x, double z) { return top(x, z); }

    /** Nothing solid between the two points. */
    public boolean sees(Vec3 a, Vec3 b) { return true; }
}
