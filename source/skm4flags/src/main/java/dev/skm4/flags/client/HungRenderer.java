package dev.skm4.flags.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.flags.Dial;
import dev.skm4.flags.Hung;
import dev.skm4.flags.Point;
import dev.skm4.flags.compat.Craft;
import dev.skm4.flags.compat.Shadows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class HungRenderer extends EntityRenderer<Hung> {
    HungRenderer(EntityRendererProvider.Context c) { super(c); }

    static int drawn;

    @Override public boolean shouldRender(Hung h, Frustum f, double x, double y, double z) {
        AABB b = Craft.toWorld(h.level(), h.position(), h.getBoundingBoxForCulling());
        double dx = Math.max(0, Math.max(b.minX - x, x - b.maxX)), dy = Math.max(0, Math.max(b.minY - y, y - b.maxY)), dz = Math.max(0, Math.max(b.minZ - z, z - b.maxZ)), d = dx * dx + dy * dy + dz * dz;
        // Small things are not seen as far as large ones.
        double see = Math.min(160, 40 + 70 * Math.max(h.spec().kind().line ? 1 : 0, Math.max(h.spec().blocks(Dial.WIDTH), h.spec().blocks(Dial.HEIGHT)))) * Entity.getViewScale();
        return d < see * see && f.isVisible(b);
    }

    @Override public void render(Hung h, float yaw, float part, PoseStack p, MultiBufferSource buffers, int packed) {
        ClientLevel level = (ClientLevel) h.level();
        Look look = look(h);
        Vec3 at = h.position(), cam = Craft.into(level, at, entityRenderDispatcher.camera.getPosition());
        light(look, level, at);
        AABB b = h.getBoundingBoxForCulling();
        double dx = Math.max(0, Math.max(b.minX - cam.x, cam.x - b.maxX)), dy = Math.max(0, Math.max(b.minY - cam.y, cam.y - b.maxY)), dz = Math.max(0, Math.max(b.minZ - cam.z, cam.z - b.maxZ)), d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        boolean shadow = Shadows.now();
        if (shadow && d > 48) return;
        if (!shadow) drawn++;
        Vec3 seen = Craft.toWorld(level, at);
        Draw.piece(look, p, buffers, cam.subtract(at).toVector3f(), look.light, Wind.now, Wind.at(seen.x, seen.z, look.open), Wind.x, Wind.z, shadow ? 2 : d < 28 ? 0 : d < 64 ? 1 : 2);
    }

    static Look look(Hung h) {
        if (!(h.drawn instanceof Look l) || l.spec != h.spec()) h.drawn = new Look(h.spec(), h.points(), h.turn(), h.getId() * 31);
        return (Look) h.drawn;
    }

    /** Reads the light now and then, not in every frame. */
    private static void light(Look k, ClientLevel level, Vec3 at) {
        long now = level.getGameTime();
        if (now - k.lit < 10 && now >= k.lit) return;
        k.lit = now + (k.seed & 7) - 7;
        BlockPos first = BlockPos.containing(at);
        k.light = at(level, first);
        float open = Wind.open(level, first);
        if (!k.stretches.isEmpty()) {
            open = 0;
            int n = 0;
            for (Look.Stretch s : k.stretches) for (int i = 0; i < s.light.length; i++) {
                Vector3f c = s.cord[i];
                BlockPos p = BlockPos.containing(at.x + c.x, at.y + c.y - 0.1, at.z + c.z);
                s.light[i] = at(level, p);
                open += LightTexture.sky(s.light[i]) / 15F;
                n++;
            }
            open = level.dimensionType().hasSkyLight() ? open / n : 0.3F;
            for (Look.Bit b : k.bits) { Look.Stretch s = k.stretches.get(b.stretch); b.light = s.light[Math.clamp(Math.round((float) s.u(s.a.distanceTo(new Vec3(b.left)) ) * (s.light.length - 1)), 0, s.light.length - 1)]; }
        }
        k.open += (open - k.open) * (k.open == 1 && k.lit < 0 ? 1 : 0.5F);
    }
    private static int at(ClientLevel l, BlockPos p) {
        int a = LevelRenderer.getLightColor(l, p);
        // Inside a post or at a slab it is dark; then the place below or above counts.
        return LightTexture.sky(a) + LightTexture.block(a) > 0 ? a : Math.max(LevelRenderer.getLightColor(l, p.below()), LevelRenderer.getLightColor(l, p.above()));
    }

    @Override public ResourceLocation getTextureLocation(Hung h) { return ResourceLocation.withDefaultNamespace("textures/misc/white.png"); }
}
