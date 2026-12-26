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
    /** The best place of the last search, for the log. */
    static String last = "";

    private static final float FAR = 4.4F, TOO_NEAR = 1.3F, FIRST = 1.04F;

    /** From close by it needs a wider lens. */
    float lens() { return 60 + 28 * Math.max(0, Math.min(1, (3.4F - far) / 2)); }

    /** left, right: the scene for a camera on side 1 and on side -1. Null: there is no room for a camera here. */
    static Stage find(Show left, Show right) {
        Theme theme = left.theme;
        Site site = left.site;
        Vec3 out = Vec3.directionFromRotation(0, site.yaw()), land = site.land();
        Vec3 door = theme.falls() ? land.add(0, site.tall() - 0.4, 0) : site.gate().add(out.scale(0.6)).add(0, 1.1, 0);
        // A door leaf stands in the front half of its block.
        Vec3 skin = site.gate().add(out.scale(theme == Theme.DEEP ? 0.55 : 0.2)).add(0, 1.2, 0);
        Vec3[] all = {land.add(0, 0.3, 0), land.add(0, 1.6, 0), door, door.add(0, -0.7, 0)};
        // Water may still have been flowing back when the server looked.
        boolean wet = site.wet() || !Minecraft.getInstance().level.getFluidState(BlockPos.containing(land.add(0, 1, 0))).isEmpty();
        float best = 0, wish = switch (theme) { case ELYTHIA, CAVARYN -> 50; case THORAXIS, OTHER -> 34; case NETHER, DEEP -> 40; default -> 30; };
        Stage found = null;
        for (float down : new float[] {8, 17, 28, 0}) for (float off : new float[] {wish, 28, 60, 15, 75, 90, 110}) for (int side : new int[] {1, -1}) {
            Act act = (side > 0 ? left : right).act;
            // The camera follows the figure, so the whole course has to be free, not only its beginning.
            float d = FAR, green = 0;
            for (int i = 0; i <= 5 && d >= TOO_NEAR; i++) {
                Shot.Look l = Shot.at(act, act.back * i / 5, site.gate(), site.yaw(), land, site.tall(), side, 0, off, down, FAR);
                d = Math.min(d, free(l.focus(), Vec3.directionFromRotation(l.pitch(), l.yaw()), FAR * FIRST) / FIRST);
            }
            if (d < TOO_NEAR) continue;
            float seen = 0, cut = 0;
            boolean drowned = false;
            for (int i = 0; i <= 5; i += 5) {
                Shot.Look l = Shot.at(act, act.back * i / 5, site.gate(), site.yaw(), land, site.tall(), side, 0, off, down, d);
                Vec3 look = Vec3.directionFromRotation(l.pitch(), l.yaw()), cam = l.focus().subtract(look.scale(l.dist()));
                drowned |= !wet && !Minecraft.getInstance().level.getFluidState(BlockPos.containing(cam)).isEmpty();
                for (Vec3 v : all) if (clear(cam, v)) seen += 0.5F;
                // The way out itself, above all in the beginning.
                if (!theme.falls() && !clear(cam, skin)) cut += i == 0 ? 1.4F : 0.4F;
                // The whole figure belongs into the picture.
                Pose p = act.at(act.back * i / 5);
                Vec3 who = land.add(out.scale(theme.falls() ? 0 : p.get(Pose.Ch.F) - site.reach())).add(0, 0.95, 0).subtract(cam);
                if (i > 0) cut += Math.max(0, 2.1F - (float) who.length()) * 1.3F + Math.max(0, (float) Math.toDegrees(Math.acos(Math.min(1, who.normalize().dot(look)))) - 18) / 12;
                // Leaves and grass right in front of the lens.
                for (double step = 0; step < l.dist() - 0.8; step += 0.4) if (green(cam.add(look.scale(step)))) green += step < 1 ? 0.5F : 0.15F;
            }
            if (drowned) continue;
            float score = 2 * d / FAR + 1.2F * seen - Math.abs(off - wish) / 45 - Math.abs(down - 8) / 22 - Math.min(2, green) - Math.min(2, cut);
            if (score > best) { best = score; found = new Stage(side, off, down, d); }
        }
        last = String.format(java.util.Locale.ROOT, "%.1f of 2.0, %s, %s", best, found, site);
        return best < 2.0F ? null : found;
    }

    private static boolean green(Vec3 v) {
        var s = Minecraft.getInstance().level.getBlockState(BlockPos.containing(v));
        return !s.isAir() && !(s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) && !(s.getBlock() instanceof net.minecraft.world.level.block.Portal);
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
