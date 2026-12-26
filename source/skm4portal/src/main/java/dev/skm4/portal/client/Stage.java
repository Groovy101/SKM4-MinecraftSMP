package dev.skm4.portal.client;

import dev.skm4.portal.Site;
import dev.skm4.portal.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Looks for a place for the camera: beside the way out, with a free view of the portal and of the figure. */
record Stage(int side, float off, float down, float far) {
    private static final float FAR = 4.4F, TOO_NEAR = 2.3F;

    /** Null: there is no room for a camera here. */
    static Stage find(Theme theme, Site site) {
        Vec3 out = Vec3.directionFromRotation(0, site.yaw()), land = site.land();
        Vec3 way = theme.falls() ? Vec3.ZERO : land.subtract(site.gate()).multiply(1, 0, 1);
        Vec3 door = theme.falls() ? land.add(0, site.tall() - 0.4, 0) : site.gate().add(out.scale(0.6)).add(0, 1.1, 0), focus = land.subtract(way.scale(0.4)).add(0, 1.15, 0);
        float best = 0, wish = switch (theme) { case ELYTHIA, CAVARYN -> 50; case THORAXIS, OTHER -> 34; case NETHER, DEEP -> 40; default -> 30; };
        Stage found = null;
        for (float down : new float[] {8, 17, 28, 0}) for (float off : new float[] {wish, 28, 60, 15, 75, 90, 110}) for (int side : new int[] {1, -1}) {
            Vec3 look = Vec3.directionFromRotation(down, site.yaw() - side * off + 180);
            float d = free(focus, look, FAR);
            if (d < TOO_NEAR) continue;
            Vec3 cam = focus.subtract(look.scale(d));
            if (!Minecraft.getInstance().level.getFluidState(BlockPos.containing(cam)).isEmpty() && !site.wet()) continue;
            float seen = 0;
            Vec3[] all = {land.add(0, 0.3, 0), land.add(0, 1.6, 0), door, door.add(0, -0.7, 0)};
            for (Vec3 v : all) if (clear(cam, v)) seen++;
            float score = 2 * d / FAR + 1.2F * seen - Math.abs(off - wish) / 45 - Math.abs(down - 8) / 22;
            if (score > best) { best = score; found = new Stage(side, off, down, d); }
        }
        return best < 2.6F ? null : found;
    }

    private static boolean clear(Vec3 from, Vec3 to) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    /** How far the camera can go back from there before it meets a block. */
    static float free(Vec3 from, Vec3 look, float far) {
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.level.clip(new ClipContext(from, from.subtract(look.scale(far + 0.3)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? far : Math.max(0, (float) hit.getLocation().distanceTo(from) - 0.3F);
    }
}
