package dev.skm4.core.legendary;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Weapon abilities. Every special effect only touches hostile mobs (or mobs attacking the wielder):
 * never players, pets, villagers or farm animals, and never blocks (no fire, no griefing).
 * Plain melee damage is untouched, so PvP stays a normal sword fight.
 */
public final class Abilities {
    private Abilities() {}

    public static boolean valid(LivingEntity e, LivingEntity user) {
        if (e == user || !e.isAlive() || e instanceof Player || e instanceof ArmorStand) return false;
        if (e instanceof OwnableEntity o && o.getOwnerUUID() != null) return false;
        if (e instanceof Enemy) return true;
        return e instanceof Mob m && m.getTarget() == user;
    }

    private static List<LivingEntity> around(ServerLevel level, Vec3 at, double r, LivingEntity user) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
                e -> valid(e, user) && e.position().distanceToSqr(at) <= r * r);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float vol, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, vol, pitch);
    }

    private static void ring(ServerLevel level, Vec3 c, double r, ParticleOptions p, int points) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            level.sendParticles(p, c.x + Math.cos(a) * r, c.y + 0.2, c.z + Math.sin(a) * r, 1, 0, 0.05, 0, 0.01);
        }
    }

    // ---- passives (melee hit) -------------------------------------------------------------

    public static void onHit(Legend legend, LivingEntity target, LivingEntity attacker) {
        if (!(target.level() instanceof ServerLevel level) || !valid(target, attacker)) return;
        switch (legend) {
            case TEMPEST_EDGE -> {
                if (attacker.getRandom().nextFloat() < 0.2F) {
                    int chained = 0;
                    for (LivingEntity e : around(level, target.position(), 5, attacker)) {
                        if (e == target || chained >= 2) continue;
                        e.hurt(attacker.damageSources().indirectMagic(attacker, attacker), 4.0F);
                        line(level, target.position().add(0, 1, 0), e.position().add(0, 1, 0));
                        chained++;
                    }
                    if (chained > 0) sound(level, target.position(), SoundEvents.TRIDENT_HIT, 0.8F, 1.6F);
                }
            }
            case FROSTFANG -> {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), attacker);
                target.setTicksFrozen(Math.min(target.getTicksFrozen() + 60, 220));
                level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY(1), target.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
            }
            case SOULREAPER -> {
                attacker.heal(2.0F);
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), attacker);
                level.sendParticles(ParticleTypes.SOUL, target.getX(), target.getY(1), target.getZ(), 5, 0.3, 0.3, 0.3, 0.02);
            }
            case EMBERBRAND -> {
                target.igniteForSeconds(5.0F);
                level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY(0.5), target.getZ(), 10, 0.3, 0.4, 0.3, 0.03);
            }
            case VOIDPIERCER -> {
                if (target.isAlive() && target.getHealth() <= target.getMaxHealth() * 0.3F) {
                    target.invulnerableTime = 0;
                    target.hurt(attacker.damageSources().indirectMagic(attacker, attacker), 6.0F);
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, target.getX(), target.getY(0.5), target.getZ(), 20, 0.3, 0.5, 0.3, 0.05);
                    sound(level, target.position(), SoundEvents.ENDERMAN_HURT, 0.6F, 1.8F);
                }
            }
        }
    }

    private static void line(ServerLevel level, Vec3 a, Vec3 b) {
        int steps = (int) Math.max(4, a.distanceTo(b) * 3);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = a.lerp(b, i / (double) steps);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    // ---- right-click abilities --------------------------------------------------------------

    public static boolean activate(Legend legend, ServerLevel level, ServerPlayer player) {
        return switch (legend) {
            case TEMPEST_EDGE -> tempest(level, player);
            case FROSTFANG -> frostNova(level, player);
            case SOULREAPER -> reap(level, player);
            case EMBERBRAND -> flameWave(level, player);
            case VOIDPIERCER -> blink(level, player);
        };
    }

    /** Calls a lightning strike (visual only: no fire, no charged creepers) where you look, up to 24 blocks. */
    private static boolean tempest(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(24));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 blockEnd = block.getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, blockEnd,
                player.getBoundingBox().expandTowards(look.scale(24)).inflate(1.0),
                e -> e instanceof LivingEntity le && valid(le, player), eye.distanceToSqr(blockEnd));
        Vec3 at = hit != null ? hit.getEntity().position() : blockEnd;
        // The bolt only exists on nearby clients: a real server-side bolt would still power lightning rods,
        // strip copper oxidation and send a game event, even when marked visual-only.
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            var packet = new net.minecraft.network.protocol.game.ClientboundAddEntityPacket(bolt.getId(), java.util.UUID.randomUUID(),
                    at.x, at.y, at.z, 0.0F, 0.0F, EntityType.LIGHTNING_BOLT, 0, Vec3.ZERO, 0.0);
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(at) < 96 * 96) p.connection.send(packet);
            }
        }
        for (LivingEntity e : around(level, at, 3.0, player)) {
            e.hurt(player.damageSources().indirectMagic(player, player), 10.0F);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.5, at.z, 40, 1.0, 0.6, 1.0, 0.2);
        return true;
    }

    /** Frost Nova: 6 damage, Slowness IV and freezing to hostile mobs within 6 blocks. */
    private static boolean frostNova(ServerLevel level, ServerPlayer player) {
        Vec3 c = player.position();
        for (LivingEntity e : around(level, c, 6.0, player)) {
            e.hurt(player.damageSources().indirectMagic(player, player), 6.0F);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 3), player);
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), 200));
        }
        for (double r = 1; r <= 6; r += 1) ring(level, c, r, ParticleTypes.SNOWFLAKE, (int) (r * 10));
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL, c.x, c.y + 1, c.z, 40, 2, 0.5, 2, 0.1);
        sound(level, c, SoundEvents.GLASS_BREAK, 1.0F, 0.7F);
        sound(level, c, SoundEvents.PLAYER_HURT_FREEZE, 1.0F, 1.0F);
        return true;
    }

    /** Reap: a 360-degree sweep, 9 damage within 4.5 blocks, heals 1.5 per mob hit (max 6). */
    private static boolean reap(ServerLevel level, ServerPlayer player) {
        Vec3 c = player.position();
        float healed = 0;
        for (LivingEntity e : around(level, c, 4.5, player)) {
            e.hurt(player.damageSources().playerAttack(player), 9.0F);
            healed = Math.min(6.0F, healed + 1.5F);
            level.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY(1), e.getZ(), 6, 0.3, 0.4, 0.3, 0.03);
        }
        if (healed > 0) player.heal(healed);
        ring(level, c.add(0, 0.8, 0), 3.0, ParticleTypes.SWEEP_ATTACK, 12);
        ring(level, c, 4.0, ParticleTypes.SOUL_FIRE_FLAME, 36);
        sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        sound(level, c, SoundEvents.SOUL_ESCAPE.value(), 1.2F, 0.8F);
        return true;
    }

    /** Flame Wave: 8 damage and 6 s of burning in a 70-degree cone, 8 blocks long. Never sets blocks alight. */
    private static boolean flameWave(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        double cos = Math.cos(Math.toRadians(35));
        for (LivingEntity e : around(level, player.position(), 8.0, player)) {
            Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
            if (to.normalize().dot(look) < cos) continue;
            e.hurt(player.damageSources().playerAttack(player), 8.0F);
            e.igniteForSeconds(6.0F);
        }
        for (int d = 1; d <= 8; d++) {
            Vec3 p = eye.add(look.scale(d));
            double spread = d * 0.35;
            level.sendParticles(ParticleTypes.FLAME, p.x, p.y - 0.3, p.z, 6 + d * 2, spread, spread * 0.4, spread, 0.02);
        }
        sound(level, eye, SoundEvents.BLAZE_SHOOT, 1.0F, 0.8F);
        sound(level, eye, SoundEvents.FIRECHARGE_USE, 1.0F, 0.9F);
        return true;
    }

    /** Blink: teleport up to 10 blocks where you look, stopping before walls. Fails (no cooldown) if there is no room. */
    private static boolean blink(ServerLevel level, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        // Aiming roughly level means "go forward", so slide along the ground (with step-ups) instead of into it.
        Vec3 dir = Math.abs(player.getXRot()) < 30 ? new Vec3(look.x, 0, look.z).normalize() : look;
        double max = 10.0;
        Vec3 from = player.position();
        // Walk the whole body along the path so it can't slip through gaps smaller than the player.
        double reached = 0, lift = 0;
        for (double d = 0.25; d <= max; d += 0.25) {
            AABB base = player.getBoundingBox().move(dir.scale(d));
            if (level.noCollision(player, base.move(0, lift, 0))) {
                reached = d;
                continue;
            }
            if (lift < 1.0 && level.noCollision(player, base.move(0, lift + 0.6, 0))) {
                lift += 0.6;
                reached = d;
                continue;
            }
            break;
        }
        if (reached >= 1.0) {
            Vec3 feet = from.add(dir.scale(reached)).add(0, lift, 0);
            {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, from.x, from.y + 1, from.z, 30, 0.3, 0.6, 0.3, 0.05);
                player.teleportTo(feet.x, feet.y, feet.z);
                player.resetFallDistance();
                level.sendParticles(ParticleTypes.PORTAL, feet.x, feet.y + 1, feet.z, 40, 0.4, 0.6, 0.4, 0.3);
                sound(level, from, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.3F);
                sound(level, feet, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.5F);
                return true;
            }
        }
        sound(level, from, SoundEvents.SHULKER_BULLET_HURT, 0.6F, 0.6F);
        return false;
    }

    static float clampPitch(float p) { return Mth.clamp(p, 0.5F, 2.0F); }
}
