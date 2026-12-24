package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** An evening by the fire, over the shoulder of somebody who fishes in a cauldron. There really is a fish in it, and it flies further than he meant. */
public final class Homestead extends Part {
    private static final ItemStack ROD = new ItemStack(Items.FISHING_ROD), HOE = new ItemStack(Items.IRON_HOE), FISH = new ItemStack(Items.COD);
    private static final float PULL = 4, SLAP = 5.5F;
    private static final int COLUMNS = 4;

    private Cow cow;
    private Chicken hen;
    /** Only so that the rod looks as if it were out. It is never in the world. */
    private FishingHook cast;
    private BlockPos seat, pot, fire;
    private BlockPos[] bed;
    private Direction bedRight;
    private Vec3 farmer;
    /** The end of the rod as it was drawn last, seen from the camera. */
    private final Vector3f tip = new Vector3f();
    private boolean tipped;

    @Override public void prepare(Set set, Stage.Spot spot) {
        super.prepare(set, spot);
        shot = Shot.find(set.stage, spot, 60, 180, LENGTH, (m, t) -> {
            // Goes nearer when the fish flies.
            float k = Ease.glide(t / LENGTH), near = Ease.smooth(t / BEAT, 3.4F, 6.6F);
            return new Shot.Frame(m.air(-0.55 + 0.9 * k, 1.95 - 0.1 * k, 5.6 - 0.4 * k - 0.7 * near), m.air(0.35 - 0.15 * near, 1.0 + 0.3 * near, -0.9), 50 - 5 * near);
        }, new Vec3(-1.3, 1.6, 1.6), new Vec3(0.6, 1.8, -2.6), new Vec3(-0.2, 1, 0.3), new Vec3(2.6, 1, -1.3), new Vec3(1.2, 0.5, 0.4));
        Mark m = shot.mark;
        seat = m.cell(-1.3, 1.6);
        pot = m.cell(-0.25, 0.25);
        fire = m.cell(1.35, 0.5);
        // The bed lies across the picture, as far as the grid allows.
        bedRight = Direction.fromYRot(m.yaw() - 90);
        BlockPos middle = m.cell(0.2, -1.9);
        bed = new BlockPos[COLUMNS];
        for (int i = 0; i < COLUMNS; i++) bed[i] = middle.relative(bedRight, i - 1);
        Vec3 behind = Vec3.atBottomCenterOf(bed[1]).add(Rail.around(Vec3.ZERO, Direction.fromYRot(m.yaw()).toYRot(), -1.15, 0));
        farmer = set.stage.stand(spot, behind.x, behind.z);
        // Everything of the bed is at one height, also where the ground has a step.
        if (farmer.y > middle.getY() + 0.6 || farmer.y < middle.getY() - 0.6) farmer = new Vec3(farmer.x, middle.getY(), farmer.z);
    }

    @Override public void enter() {
        cow = set.cast.extra(EntityType.COW);
        hen = set.cast.extra(EntityType.CHICKEN);
        cast = EntityType.FISHING_BOBBER.create(set.level);
        tipped = false;
    }

    @Override public void away() { Warp.away(cow); Warp.away(hen); }

    /** Her head, where the fish ends up. */
    private Vec3 hat(float b) { return farmer.add(0, 1.86 * (1 - 0.3 * Moves.wobble((b - SLAP) * BEAT)), 0); }

    @Override public void pose(Pupils p, float t, float b) {
        Mark m = shot.mark;
        Vec3 pond = Vec3.atBottomCenterOf(pot).add(0, 0.9, 0), sits = Vec3.atBottomCenterOf(seat).add(0, 0.5, 0);
        float nibble = Ease.window(b, 2.2F, 2.6F, 3, 3.4F) * Mth.sin(b * 26), back = Ease.smooth(b, 3.1F, 3.8F) * (1 - Ease.span(b, PULL - 0.12F, PULL));
        float pull = -0.2F * back + (b < PULL ? 0 : Ease.pop(Ease.span(b, PULL, PULL + 0.5F))) * (1 - Ease.smooth(b, 5.6F, 6.6F)), sorry = Ease.pop(Ease.span(b, SLAP + 0.7F, SLAP + 1.4F));
        var he = p.hakim.put(sits, Mark.towards(sits, pond)).hold(ROD, null);
        he.fishing = cast;
        he.gesture(Moves.mix(Moves.both(Moves.sit(t, 0.55F), Moves.fish(pull + 0.03F * nibble)), Moves.both(Moves.sit(t, 0.55F), Moves.shrug(1)), sorry * 0.9F));
        he.tilt(10 * back - 9 * Math.max(0, pull) * (1 - sorry), 0);
        he.squash(1 - 0.08F * back + 0.06F * Moves.wobble((b - PULL) * BEAT));
        if (b < PULL + 0.1F) he.lookAt(pond.add(0, 0.5, 0));
        else he.lookAt(b < SLAP ? fish(b).add(0, 0.6, 0) : hat(b).add(0, 0.3, 0));
        he.carry((pose, buffers, light) -> tip(he, pose), null);

        // She works in time with the music until something wet lands on her head.
        float dt = (b - SLAP) * BEAT, work = b < 4.5F ? Moves.blow((b - Math.round(b - 0.25F)) * BEAT) : 0, upset = Ease.pop(Ease.span(b, SLAP + 0.5F, SLAP + 1.1F));
        int column = Mth.clamp((int) (b / 1.0F), 0, COLUMNS - 1);
        Vec3 crop = Vec3.atBottomCenterOf(bed[Math.min(column, 2)]);
        float yaw = Mark.towards(farmer, Vec3.atBottomCenterOf(bed[1])), aim = Mark.towards(farmer, crop);
        var she = p.farah.put(farmer, Mth.rotLerp(0.5F * (1 - upset), yaw, aim)).hold(HOE, null);
        she.gesture(Moves.mix(Moves.both(Moves.idle(t, 2), Moves.hammer(work)), Moves.both(Moves.idle(t, 2), Moves.hips()), upset));
        she.squash(1 - 0.36F * Moves.wobble(dt));
        she.tilt(7 * Math.max(0, -work * 4) * (b < 4.5F ? 1 : 0), 0);
        if (b < SLAP - 0.8F) she.lookAt(crop.add(0, 0.9, 0));
        else if (dt < 0.3F) she.lookAt(fish(b).add(0, 0.2, 0));
        else she.lookAt(sits.add(0, 1, 0));

        float chew = Mth.sin(t * 9) * 3, turned = Ease.smooth(b, PULL + 0.2F, SLAP);
        Vec3 herd = m.on(3.0, -1.1);
        float cowYaw = m.face(-62);
        Cast.put(cow, herd, cowYaw, 6 + chew - 14 * turned, 0, 0);
        cow.yHeadRot = cow.yHeadRotO = cowYaw + 12 * Mth.sin(t * 0.9F) + 26 * turned;
        Warp.of(cow).reset().squash(1 + 0.015F * Mth.sin(t * 3));

        float peck = Math.max(0, Mth.sin(b * Mth.PI * 2)) * (Mth.sin(b * 1.3F) > 0 ? 1 : 0);
        Cast.put(hen, m.along(3.0 - 0.1 * b, 0.25), m.face(-75), 50 * peck, b * 1.4F, 0.5F);
        Warp.of(hen).reset();
    }

    private Vec3 fish(float b) {
        Vec3 from = Vec3.atBottomCenterOf(pot).add(0, 0.8, 0), to = hat(b).add(0, 0.07, 0);
        float k = Ease.clamp((b - PULL) / (SLAP - PULL));
        return from.lerp(to, k).add(0, 1.75 * Moves.arc(k), 0);
    }

    /** Where the string leaves the rod: the upper right corner of its picture, wherever the hand has taken it. */
    private void tip(Actor who, PoseStack p) {
        p.pushPose();
        Minecraft.getInstance().getItemRenderer().getModel(ROD, set.level, who, 0).applyTransform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, p, false);
        p.last().pose().transformPosition(tip.set(0.44F, 0.44F, 0));
        p.popPose();
        tipped = true;
    }

    private void line(WorldDraw w, Vec3 to) {
        VertexConsumer v = w.buffers().getBuffer(RenderType.lineStrip());
        Vec3 a = new Vec3(tip.x, tip.y, tip.z), z = to.subtract(w.cam());
        for (int i = 0; i <= 16; i++) {
            float k = i / 16F;
            Vec3 at = a.lerp(z, k).add(0, -0.22 * Moves.arc(k), 0), d = z.subtract(a).normalize();
            v.addVertex(w.pose().last(), (float) at.x, (float) at.y, (float) at.z).setColor(0xFF202020).setNormal(w.pose().last(), (float) d.x, (float) d.y, (float) d.z);
        }
        w.buffers().endBatch(RenderType.lineStrip());
    }

    @Override public void draw(WorldDraw w, float t, float b) {
        super.draw(w, t, b);
        Vec3 pond = Vec3.atBottomCenterOf(pot);
        Vec3 flames = Vec3.atBottomCenterOf(fire);
        if (w.solid()) {
            int light = Bits.light(w, pond.add(0, 1, 0));
            Bits.block(w, Blocks.DARK_OAK_SLAB.defaultBlockState(), Vec3.atBottomCenterOf(seat), 1.001F, 1, 0, 0, light);
            float gulp = 1 + 0.12F * Moves.wobble((b - PULL) * BEAT);
            Bits.block(w, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3), pond, 1.001F, gulp, 0, 0, light, 0x3F86E4);
            Bits.block(w, Blocks.CAMPFIRE.defaultBlockState(), flames, 1.001F, 1.001F, 0, 0, 0xF000F0);
            BlockState log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
            for (int i = 0; i < COLUMNS; i++) {
                Vec3 at = Vec3.atBottomCenterOf(bed[i]);
                boolean end = i == COLUMNS - 1;
                // A trough of earth, a third of a block high.
                Bits.block(w, Blocks.FARMLAND.defaultBlockState(), at, 1.001F, 0.38F, 0, 0, light);
                float grown = b - i - 0.15F, k = Ease.span(grown, 0, 0.45F);
                if (end) grown = b + 1;
                int age = (int) Mth.clamp(end ? 7 : grown * 5 + 2, 1, 7);
                Bits.block(w, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age), at.add(0, 0.355, 0), 1, 0.72F * (end ? 1 : 0.55F + 0.45F * Ease.pop(k)) + 0.12F * Moves.wobble((b - i - 0.6F) * BEAT), 0, 0, light);
            }
            for (int i = -1; i <= COLUMNS; i += COLUMNS + 1) {
                Vec3 at = Vec3.atBottomCenterOf(bed[0].relative(bedRight, i)).subtract(bedRight.getStepX() * 0.25 * Mth.sign(i), 0, bedRight.getStepZ() * 0.25 * Mth.sign(i));
                Bits.block(w, log.setValue(RotatedPillarBlock.AXIS, bedRight.getClockWise().getAxis()), at, 0.52F, 0.45F, 0, 0, light);
            }
            Vec3 fish = fish(b);
            float dt = (b - SLAP) * BEAT, yaw = shot.mark.yaw();
            if (b > PULL && b < SLAP) Bits.item(w, FISH, fish, 0.75F, yaw, 720 * Ease.span(b, PULL, SLAP), 0, light);
            // On her head it flaps a last time, then hangs down on both sides.
            else if (b >= SLAP) Bits.item(w, FISH, fish.add(0, 0.05 + 0.12 * Math.max(0, Moves.wobble(dt - 0.08F)), 0), 0.75F, yaw + 14 * Mth.sin(dt * 25) * (float) Math.exp(-dt * 3), -45 + 16 * Mth.sin(dt * 21) * (float) Math.exp(-dt * 2.5), 0, light);
            Vec3 bob = b < PULL ? pond.add(0.05, 0.93 - 0.07 * Ease.window(b, 2.2F, 2.6F, 3, 3.4F) * Math.abs(Mth.sin(b * 13)), 0) : b < SLAP ? fish : fish.add(0, 0.1, 0);
            if (b < PULL) Bits.block(w, Blocks.RED_CONCRETE.defaultBlockState(), bob, 0.1F, 0.1F, 45, 0, light);
            if (tipped) line(w, bob.add(0, 0.08, 0));
            tipped = false;
        }
        Bits.smoke(w, flames.add(0, 0.7, 0), t + 9, 3.2F, 0xA8A29C);
        Bits.dust(w, pond.add(0, 0.9, 0), 0.9F, (b - PULL) * BEAT / 0.8F, 16, 7, 0x9CCBF2);
        Bits.dust(w, hat(b), 0.6F, (b - SLAP) * BEAT / 0.7F, 12, 9, 0x9CCBF2);
        for (int i = 0; i < 4; i++) Bits.dust(w, Vec3.atBottomCenterOf(bed[Math.min(i, 2)]).add(0, 0.5, 0), 0.5F, (b - i) * BEAT / 0.6F, 6, i, 0x9C7450);
        float flicker = 0.85F + 0.1F * Mth.sin(t * 13) + 0.05F * Mth.sin(t * 29);
        Fx.glow(w, flames.add(0, 0.6, 0), 2.6F * flicker, 0xFFA040, 0.26F * flicker);
    }

    @Override public int side() { return 1; }
    @Override public float sun(float t) { return 9300 + t * 25; }
    @Override public Look.Grade grade(float t) { return Look.PLAIN.warmth(0.4F).bloom(0.4F).focus(6, 0.35F); }

    @Override public void sounds(Cues c) {
        for (int i = 0; i < 4; i++) { int n = i; c.at(i, () -> sound(SoundEvents.HOE_TILL, Vec3.atCenterOf(bed[Math.min(n, 2)]), 0.95F + n * 0.05F, 0.7F)); }
        c.at(0.2F, () -> sound(SoundEvents.CAMPFIRE_CRACKLE, Vec3.atCenterOf(fire), 1, 1));
        c.at(3.4F, () -> sound(SoundEvents.CAMPFIRE_CRACKLE, Vec3.atCenterOf(fire), 0.9F, 1));
        c.at(PULL, () -> sound(SoundEvents.FISHING_BOBBER_SPLASH, Vec3.atCenterOf(pot), 1.1F, 0.6F));
        c.at(SLAP, () -> sound(SoundEvents.SLIME_BLOCK_PLACE, farmer, 1.2F, 0.9F));
        c.at(6.6F, () -> sound(SoundEvents.COW_AMBIENT, farmer, 1, 0.6F));
    }
}
