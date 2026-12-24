package dev.skm4.peek.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.peek.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Items on their way between a player and a container, and things just made. */
final class Flights {
    private static final int MOST = 48;
    private static final List<Flight> ALL = new ArrayList<>();
    private static final Vector3f SPOT = new Vector3f();

    private static final class Flight {
        final Figure f;
        final ItemStack item;
        final byte way;
        final BlockPos block;
        final int other;
        final float life, side, spin;
        float t;

        Flight(Figure f, Net.Moved p, float delay, int n) {
            this.f = f;
            item = p.item();
            way = p.way();
            block = p.block();
            other = p.other();
            life = way == Net.Moved.MADE ? 1.0F : 0.5F;
            t = -delay;
            side = (float) (Math.random() - 0.5) * 0.35F + (n - 1) * 0.12F;
            spin = (float) Math.random() * 360;
        }
    }

    private Flights() {}

    static boolean none() {
        return ALL.isEmpty();
    }

    static void clear() {
        ALL.clear();
    }

    static void add(Figure f, Net.Moved p) {
        if (f.hidden || !PeekSettings.FLIGHTS.get() || !PeekSettings.PANELS.get() || p.item().isEmpty() || ALL.size() >= MOST) return;
        // A whole stack flies as a little flock
        int n = p.way() == Net.Moved.MADE || p.item().getCount() < 8 ? 1 : p.item().getCount() < 33 ? 2 : 3;
        long waiting = ALL.stream().filter(o -> o.f == f && o.t < 0).count();
        for (int i = 0; i < n; i++) ALL.add(new Flight(f, p, 0.07F * i + 0.05F * waiting, i));
        if (p.way() == Net.Moved.MADE) Peers.sound(f, SoundEvents.ITEM_PICKUP, 0.16F, 0.85F);
    }

    static void step(float dt) {
        ALL.removeIf(o -> {
            float before = o.t;
            o.t += dt / o.life;
            if (before < 1 && o.t >= 1 && o.way != Net.Moved.MADE) Peers.sound(o.f, SoundEvents.ITEM_PICKUP, 0.10F, 1.7F);
            return o.t >= 1 || o.f.player.isRemoved();
        });
    }

    private static Vec3 hands(Figure f, float partial, float up) {
        float yaw = Place.bodyYaw(f.player, partial) * Mth.DEG_TO_RAD, size = Place.size(f.player);
        Place.point(f, 0, 0, 0, 0.1F, SPOT);
        float forward = SPOT.z * size;
        return f.player.getPosition(partial).add(-Mth.sin(yaw) * forward, (SPOT.y + up) * size, Mth.cos(yaw) * forward);
    }

    static void draw(PoseStack pose, Vec3 eye, Frustum frustum, MultiBufferSource buffers, float partial) {
        if (ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        for (Flight o : ALL) {
            if (o.t < 0 || o.f.hidden) continue;
            Vec3 at;
            float size;
            if (o.way == Net.Moved.MADE) {
                // Jumps out of the panel, hangs there for a moment, and is taken
                float up = o.t < 0.35F ? Figure.spring(o.t / 0.35F) : 1 - Math.max(0, (o.t - 0.7F) / 0.3F);
                at = hands(o.f, partial, 0.15F + 0.55F * up);
                size = Math.min(1, o.t * 5) * Math.min(1, (1 - o.t) * 4) * 0.9F;
            } else {
                Vec3 there = null;
                if (o.block != null) there = Vec3.atLowerCornerWithOffset(o.block, 0.5, 0.75, 0.5);
                else {
                    Entity e = mc.level.getEntity(o.other);
                    if (e != null) there = e.getPosition(partial).add(0, e.getBbHeight() * 0.6, 0);
                }
                if (there == null) continue;
                Vec3 here = hands(o.f, partial, 0);
                Vec3 from = o.way == Net.Moved.FROM_PLAYER ? here : there, to = o.way == Net.Moved.FROM_PLAYER ? there : here;
                if (from.distanceToSqr(to) > 24 * 24) continue;
                float k = Figure.ease(o.t);
                Vec3 across = to.subtract(from);
                double lift = 0.35 + across.length() * 0.18;
                at = from.add(across.scale(k)).add(-across.z * o.side * 4 * k * (1 - k), lift * 4 * k * (1 - k), across.x * o.side * 4 * k * (1 - k));
                size = (0.45F + 0.55F * Mth.sin(k * Mth.PI)) * 0.8F;
            }
            if (size <= 0.02F || !frustum.isVisible(new AABB(at.x - 0.3, at.y - 0.3, at.z - 0.3, at.x + 0.3, at.y + 0.6, at.z + 0.3))) continue;
            pose.pushPose();
            pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(o.spin + o.t * 300));
            pose.scale(size, size, size);
            BlockPos cell = BlockPos.containing(at);
            int light = LevelRenderer.getLightColor(mc.level, cell);
            // Never pitch black, even when the arc grazes a wall
            light = LightTexture.pack(Math.max(6, LightTexture.block(light)), LightTexture.sky(light));
            mc.getItemRenderer().renderStatic(o.item, ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
            pose.popPose();
        }
    }
}
