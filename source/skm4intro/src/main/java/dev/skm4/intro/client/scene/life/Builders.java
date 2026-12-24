package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** Two of them put a little house together, block by block. Seen from the grass, with a wide lens. The last block is the chimney, and it comes from above. */
public final class Builders extends Part {
    /** lands: the beat at which this block is in its place. */
    private record Piece(int x, int y, int z, BlockState s, float lands) {}

    private static final float FLIGHT = 0.9F, SLAM = 6;
    private static final ItemStack HAMMER = new ItemStack(Items.MACE);
    private static final BlockState BRICKS = Blocks.BRICKS.defaultBlockState();

    private final List<Piece> house = new ArrayList<>();
    /** The block of the house that is its middle, at its front, one above the ground. */
    private BlockPos foot;
    /** Which way is right and back for somebody who looks at the front of it. Only quarter turns. */
    private Direction right, back;
    private Vec3 chimney;
    private int light;

    @Override public void prepare(Set set, Stage.Spot spot) {
        super.prepare(set, spot);
        shot = Shot.find(set.stage, spot, 215, 180, LENGTH, (m, t) -> {
            float k = Ease.glide(t / LENGTH);
            return new Shot.Frame(m.air(-3.9 + 1.9 * k, 0.7 + 0.35 * k, 8.6 - 1.2 * k), m.air(0.45 - 0.15 * k, 3.2 + 0.35 * k, -0.6), 66);
        }, new Vec3(2.7, 1.6, 1), new Vec3(-0.5, 3, 0), new Vec3(0, 5.5, -1), new Vec3(-2, 1.5, 0));
        Mark m = shot.mark;
        back = Direction.fromYRot(m.yaw()).getOpposite();
        right = back.getClockWise();
        Vec3 front = m.air(0, 0, 0.2);
        int y = -1000;
        for (int i = -2; i <= 2; i++) for (int j = 0; j <= 2; j++) {
            Vec3 p = front.add(right.getStepX() * i + back.getStepX() * j, 0, right.getStepZ() * i + back.getStepZ() * j);
            y = Math.max(y, (int) Math.ceil(set.stage.stand(spot, p.x, p.z).y - 0.01));
        }
        foot = BlockPos.containing(front.x, y, front.z);
        plan(spot);
        chimney = at(1, 4, 1).add(0, 0.5, 0);
        light = 0xF000F0;
    }

    private void plan(Stage.Spot spot) {
        BlockState log = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), wall = Blocks.WHITE_TERRACOTTA.defaultBlockState(), glass = Blocks.YELLOW_STAINED_GLASS.defaultBlockState(), stone = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState up = Blocks.MANGROVE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back), down = up.setValue(StairBlock.FACING, back.getOpposite());
        BlockState eaves = Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back);
        BlockState ridge = Blocks.MANGROVE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        List<Piece> raw = new ArrayList<>();
        for (int y = 0; y < 3; y++) for (int x = -2; x <= 2; x++) for (int z = 0; z <= 2; z++) {
            boolean side = Math.abs(x) == 2, corner = side && z != 1;
            if (!side && z != 0 || y == 2 && !side) continue;
            BlockState s = corner ? log : y == 0 ? stone : side && z == 1 && y == 1 || z == 0 && Math.abs(x) == 1 && y == 1 ? glass : wall;
            if (x == 0 && z == 0) s = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, back).setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
            raw.add(new Piece(x, y, z, s, 0));
        }
        for (int x : new int[] {-2, 2}) raw.add(new Piece(x, 3, 1, wall, 0));
        for (int x = -3; x <= 3; x++) raw.add(new Piece(x, 2, -1, Math.abs(x) == 3 ? eaves : up, 0));
        for (int x = -3; x <= 3; x++) raw.add(new Piece(x, 2, 3, down, 0));
        for (int x = -3; x <= 3; x++) raw.add(new Piece(x, 3, 0, Math.abs(x) == 3 ? eaves : up, 0));
        for (int x = -3; x <= 3; x++) raw.add(new Piece(x, 3, 2, down, 0));
        for (int x = -3; x <= 3; x++) if (x != 1) raw.add(new Piece(x, 4, 1, ridge, 0));
        // The first third stands already, and what she stands on. The rest comes in little groups on every half beat.
        int first = raw.size() / 3;
        for (int i = 0; i < raw.size(); i++) {
            float k = (i - first) / (float) (raw.size() - 1 - first);
            Piece p = raw.get(i);
            house.add(new Piece(p.x, p.y, p.z, p.s, i < first || p.y == 4 && p.x < 0 || p.x == -2 && p.z == 1 ? -9 : 0.5F + Math.round(k * 8) / 2F + i % 3 * 0.12F));
        }
        // On a slope the lower side gets a wall underneath.
        if (!spot.deck()) for (int x = -2; x <= 2; x++) for (int z = 0; z <= 2; z++) {
            Vec3 p = at(x, 0, z);
            for (int d = 1; d <= 2 && set.stage.ground(p.x, p.z) < foot.getY() - d + 0.5; d++) house.add(new Piece(x, -d, z, stone, -9));
        }
    }

    /** The middle of the underside of a block of the house. */
    private Vec3 at(int x, int y, int z) { return new Vec3(foot.getX() + 0.5 + right.getStepX() * x + back.getStepX() * z, foot.getY() + y, foot.getZ() + 0.5 + right.getStepZ() * x + back.getStepZ() * z); }

    @Override public void pose(Pupils p, float t, float b) {
        Mark m = shot.mark;
        // One hammers at the corner, on every beat. Just outside the eaves, there is room for the swing.
        Vec3 corner = at(2, 1, 0), place = at(2, 0, 0).add(right.getStepX() * 1.95 - back.getStepX() * 0.95, 0, right.getStepZ() * 1.95 - back.getStepZ() * 0.95);
        place = set.stage.stand(m.spot(), place.x, place.z);
        float beat = Math.round(b), dt = (b - beat) * BEAT, glad = Ease.smooth(t, (SLAM + 0.1F) * BEAT, (SLAM + 0.7F) * BEAT);
        // Raised for the next beat, or just struck.
        float next = Moves.blow((b - beat) * BEAT);
        if (dt > 0.05F) next = Mth.lerp(Ease.smooth(dt, 0.05F, 0.28F), next, Moves.blow(dt - BEAT));
        float yaw = Mark.towards(place, corner), jump = Math.max(0, b - SLAM - 0.55F) % 1;
        float hop = b > SLAM + 0.55F ? Moves.arc(jump / 0.8F) * 0.5F : 0;
        p.aiman.put(place.add(0, hop, 0), Mth.rotLerp(glad, yaw, m.face(-25))).hold(HAMMER, null);
        p.aiman.gesture(Moves.mix(Moves.both(Moves.idle(t, 1), Moves.hammer(next)), Moves.both(Moves.idle(t, 1), Moves.cheer(t)), glad));
        p.aiman.squash(1 - 0.07F * (1 - glad) * Math.max(0, Moves.wobble(dt)) + (hop > 0 ? 0.05F : 0));
        p.aiman.lookAt(b > SLAM - 2.4F ? chimney.add(0, 1.6 * (1 - glad), 0) : corner.add(0, 0.6, 0));

        // The other one stands on the ridge with the chimney over her head.
        Vec3 ridge = at(-1, 4, 1).add(0, 0.5, 0);
        float off = SLAM - 1.6F, k = Ease.clamp((b - off) / (SLAM - off));
        // Up quickly, a moment of hanging in the air, down hard.
        double x = Ease.smooth(k * 1.25F), y = 1.5 * (k < 0.55F ? Ease.out(k / 0.55F) : 1 - Ease.in((k - 0.55F) / 0.45F)) + k * k * k;
        Vec3 her = ridge.lerp(new Vec3(chimney.x, ridge.y, chimney.z), x).add(0, y, 0);
        if (b >= SLAM) her = chimney.add(0, 1 - 0.18 * Math.max(0, Moves.wobble((b - SLAM) * BEAT)), 0);
        float air = (b - off) * BEAT, long_ = (SLAM - off) * BEAT;
        boolean flying = b > off && b < SLAM;
        p.farah.put(her, m.face(-12)).hold(null, null);
        var carried = Moves.both(flying ? Moves.mix(Moves.rest(), Moves.tuck(1), 0.55F * Moves.arc(k)) : Moves.idle(t, 4), Moves.carry());
        p.farah.gesture(b < SLAM ? carried : Moves.mix(Moves.duck(1), Moves.both(Moves.idle(t, 4), Moves.cheer(t)), Ease.pop(Ease.span(b, SLAM + 0.3F, SLAM + 1))));
        p.farah.squash(Moves.spring(air, long_));
        if (b < SLAM && !flying) p.farah.look(m.face(-20 + 14 * Mth.sin(b)), 18);
        else p.farah.look(m.face(-8), b < SLAM ? 25 : -4);
    }

    @Override public void draw(WorldDraw w, float t, float b) {
        super.draw(w, t, b);
        Mark m = shot.mark;
        float since = (b - SLAM) * BEAT, squeeze = 1 - 0.07F * Moves.wobble(since);
        double ground = foot.getY();
        if (w.solid()) {
            light = Bits.light(w, chimney.add(0, 2, 0));
            Vec3 pile = m.on(4.4, 0.2).add(0, 0.6, 0);
            for (int i = 0; i < house.size(); i++) {
                Piece p = house.get(i);
                float k = Ease.span(b, p.lands - FLIGHT, p.lands);
                if (k <= 0) continue;
                Vec3 to = at(p.x, p.y, p.z);
                to = new Vec3(to.x, ground + (to.y - ground) * (p.y < 0 ? 1 : squeeze), to.z);
                float dt = (b - p.lands) * BEAT, tall = 1 - 0.3F * Moves.wobble(dt), size = 0.35F + 0.65F * Ease.smooth(k);
                if (k < 1) {
                    float e = k * k * (3 - 2 * k), side = Ease.noise(i, 3) - 0.5F;
                    Vec3 at = pile.lerp(to, e).add(side * 1.5 * Moves.arc(k), Moves.arc(k) * (1.6 + side), 0);
                    Bits.block(w, p.s, at, size, size, (1 - e) * (260 + 200 * side), (1 - e) * 180 * side, light);
                } else {
                    Bits.block(w, p.s, to, 1.001F * (1 + (1 - tall) * 0.35F), tall * squeeze, 0, 0, light);
                }
            }
            // The chimney: over her head until it is rammed in.
            float off = SLAM - 1.6F, k = Ease.clamp((b - off) / 1.6F);
            Vec3 ridge = at(-1, 4, 1).add(0, 0.5, 0);
            double up = 1.5 * (k < 0.55F ? Ease.out(k / 0.55F) : 1 - Ease.in((k - 0.55F) / 0.45F)) + k * k * k;
            Vec3 feet = ridge.lerp(new Vec3(chimney.x, ridge.y, chimney.z), Ease.smooth(k * 1.25F)).add(0, up, 0);
            // On the way down she swings it under her feet.
            Vec3 held = feet.add(0, Mth.lerp(Ease.smooth(k, 0.55F, 0.9F), 1.98F * Math.min(1, Moves.spring((b - off) * BEAT, 9)), -1), 0);
            if (k < 1) held = held.add(Rail.around(Vec3.ZERO, m.yaw(), Math.sin(Math.PI * Ease.smooth(k, 0.55F, 0.9F)) * 0.8, 0));
            if (b >= SLAM) Bits.block(w, BRICKS, chimney.add(0, -0.02, 0), 1 + 0.12F * Math.max(0, Moves.wobble(since)), 1 - 0.18F * Moves.wobble(since), 0, 0, light);
            else Bits.block(w, BRICKS, held, 0.9F + 0.1F * k, 0.9F + 0.1F * k, 0, Ease.smooth(k, 0.55F, 0.9F) * 180, light);
            // What is still to be used, close to the camera.
            Vec3 stock = Vec3.atBottomCenterOf(m.cell(-3.5, 3.6));
            if (!clash(stock)) {
                Bits.block(w, Blocks.CRAFTING_TABLE.defaultBlockState(), stock, 1.001F, 1.001F, 0, 0, light);
                Bits.block(w, Blocks.LANTERN.defaultBlockState(), stock.add(0, 1, 0), 1, 1, 0, 0, 0xF000F0);
            }
        }
        Vec3 corner = at(2, 1, 0);
        for (int i = 1; i < SLAM; i++) {
            float dt = (b - i) * BEAT;
            Bits.sparks(w, corner.add(Rail.around(Vec3.ZERO, m.yaw(), 0.6, 0.55)), dt, 0.55F, 9, i, 0xFFD890);
            Bits.dust(w, corner.add(0, 0.2, 0), 0.7F, dt / 0.6F, 6, i, 0xE8DCC4);
        }
        Vec3 top = chimney.add(0, 0.1, 0);
        Bits.dust(w, top, 2.4F, since / 1.1F, 18, 3, 0xE8D8C0);
        for (int i = -1; i <= 1; i++) Bits.dust(w, at(i * 2, 0, -1), 1.3F, since / 1.1F, 9, 4 + i, 0xDED2B8);
        Bits.sparks(w, top, since, 1.3F, 20, 8, 0xFFC860);
        Bits.smoke(w, chimney.add(0, 1.05, 0), t - (SLAM + 0.6F) * BEAT, 2.2F, 0xF2EEE8);
        if (since > 0 && since < 1.2F) Fx.burst(w, top.add(0, 0.6, 0), 3.2F, since / 1.2F, 26, Look.GOLD);
    }

    /** Not where the camera is. */
    private boolean clash(Vec3 p) {
        for (int i = 0; i <= 4; i++) if (shot.at(LENGTH * i / 4).pos().distanceTo(p.add(0, 0.7, 0)) < 2.6) return true;
        return false;
    }

    /** Looks up after her when she jumps. */
    @Override public View camera(float t) {
        View v = super.camera(t);
        return new View(v.pos(), v.yaw(), v.pitch() - 6 * Ease.window(t / BEAT, SLAM - 2.1F, SLAM - 1.1F, SLAM - 0.7F, SLAM + 0.3F), v.roll(), v.fov());
    }

    @Override public int side() { return 1; }
    @Override public float sun(float t) { return 2300 + t * 18; }
    @Override public Look.Grade grade(float t) { return Look.PLAIN.warmth(0.3F); }

    @Override public void sounds(Cues c) {
        for (int i = 0; i < 6; i++) { int n = i; c.at(i, () -> { sound(SoundEvents.WOOD_PLACE, at(2, 1, 0), 0.9F + 0.05F * n, 0.9F); sound(SoundEvents.STONE_PLACE, at(0, 2, 0), 1.1F, 0.5F); }); }
        c.at(SLAM, () -> { sound(SoundEvents.MACE_SMASH_GROUND, chimney, 1.2F, 0.6F); sound(SoundEvents.DEEPSLATE_BRICKS_PLACE, chimney, 0.8F, 1); });
    }
}
