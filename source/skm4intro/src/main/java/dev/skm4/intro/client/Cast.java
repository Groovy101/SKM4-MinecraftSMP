package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Everybody in front of the camera. They only exist in this game: the server and other players know nothing about them. */
public final class Cast {
    /** Far below the ids that a server gives out. */
    private static int nextId = -4_000_000;
    private static final java.util.Set<Entity> HIRED = new HashSet<>();

    private final ClientLevel level;
    private final List<Entity> here = new ArrayList<>();

    Cast(ClientLevel level) { this.level = level; }

    /** skin: a picture in textures/actor, without ".png". */
    public Actor actor(String skin, boolean slim) {
        ResourceLocation at = SKM4Intro.id("textures/actor/" + skin + ".png");
        return bring(new Actor(level, skin, here.size(), at, slim));
    }

    /** The one who is watching, in their own skin. */
    public Actor self() {
        var skin = Minecraft.getInstance().player.getSkin();
        return bring(new Actor(level, "you", here.size(), skin.texture(), skin.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM));
    }

    /** An animal or a thing. It doesn't move or think by itself: call put() for every picture. */
    public <T extends Entity> T extra(EntityType<T> type) { return extra(type, null); }

    /** id: resource packs choose one of several looks by it. */
    public <T extends Entity> T extra(EntityType<T> type, java.util.UUID id) {
        T e = type.create(level);
        if (e == null) throw new IllegalStateException("cannot create " + type);
        if (id != null) e.setUUID(id);
        e.setNoGravity(true);
        e.setSilent(true);
        e.setInvulnerable(true);
        e.noPhysics = true;
        if (e instanceof Mob m) m.setNoAi(true);
        return bring(e);
    }

    private <T extends Entity> T bring(T e) {
        e.setId(nextId--);
        // Entity Culling looks for hidden things only now and then, and would leave out people for a moment after every cut.
        e.noCulling = true;
        HIRED.add(e);
        here.add(e);
        level.addEntity(e);
        return e;
    }

    /** Places an extra for this picture, without anything of the game's own smoothing between ticks. stride: how far its legs have walked, pace: how much they swing (0 to 1). */
    public static void put(Entity e, Vec3 at, float yaw, float pitch, float stride, float pace) {
        e.setPos(at);
        e.xo = e.xOld = at.x;
        e.yo = e.yOld = at.y;
        e.zo = e.zOld = at.z;
        e.setYRot(yaw);
        e.setXRot(pitch);
        e.yRotO = yaw;
        e.xRotO = pitch;
        e.setDeltaMovement(Vec3.ZERO);
        if (e instanceof LivingEntity l) {
            l.yBodyRot = l.yBodyRotO = l.yHeadRot = l.yHeadRotO = yaw;
            Stride.set(l.walkAnimation, stride, pace);
        }
    }

    void dismiss() {
        for (Entity e : here) {
            HIRED.remove(e);
            level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
        }
        here.clear();
    }

    /** Animals of the world may graze in the distance, but not walk through the scene. */
    private static boolean close(Entity e) {
        View v = Intro.view();
        return v != null && e.distanceToSqr(v.pos()) < 22 * 22;
    }

    /** Asked for everything in the world, for every picture. */
    public static boolean onCamera(Entity e) { return !HIRED.isEmpty() && HIRED.contains(e); }

    public static boolean offCamera(Entity e) {
        return Intro.playing() && !HIRED.contains(e) && (e instanceof LivingEntity && close(e) || e instanceof Player || e instanceof Enemy || e instanceof ItemEntity
                || e.getCustomName() != null && e != Minecraft.getInstance().player);
    }
}
