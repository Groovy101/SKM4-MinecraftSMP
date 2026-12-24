package dev.skm4.intro.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Deck;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Night. Somebody hovers in the dark and works; the mods light up around him one by one, and he plays them like an orchestra. */
public final class Compiler extends Scene {
    private static final int MOST = 56;
    /** Bar lines: the light reaches his face, he stands up, tree and house, both hands up. */
    private static final float FACE = 2.22F, RISE = 4.44F, TOYS = 8.89F, CALL = 14.8F, SNAP = 15.62F;
    private static final Item[] PRETTY = {Items.DIAMOND_PICKAXE, Items.GRASS_BLOCK, Items.ENDER_EYE, Items.CAKE, Items.CRAFTING_TABLE, Items.AMETHYST_CLUSTER, Items.ELYTRA, Items.REDSTONE_LAMP,
            Items.GOLDEN_APPLE, Items.BOOKSHELF, Items.TRIDENT, Items.CHERRY_LEAVES, Items.SPYGLASS, Items.TNT, Items.NETHERITE_SWORD, Items.SEA_LANTERN, Items.PUMPKIN_PIE, Items.PISTON,
            Items.MUSIC_DISC_PIGSTEP, Items.JACK_O_LANTERN, Items.TOTEM_OF_UNDYING, Items.TARGET, Items.EMERALD, Items.HONEY_BLOCK, Items.BOW, Items.BEE_NEST, Items.LANTERN, Items.ENCHANTING_TABLE,
            Items.FIREWORK_ROCKET, Items.GLOWSTONE, Items.CLOCK, Items.OBSERVER, Items.NETHER_STAR, Items.MELON, Items.BREWING_STAND, Items.COPPER_BLOCK, Items.HEART_OF_THE_SEA, Items.BLUE_ICE,
            Items.COOKIE, Items.CARVED_PUMPKIN, Items.SADDLE, Items.PINK_GLAZED_TERRACOTTA, Items.ENCHANTED_BOOK, Items.WARPED_NYLIUM, Items.RABBIT_STEW, Items.LODESTONE, Items.AXOLOTL_BUCKET,
            Items.SHROOMLIGHT, Items.COMPASS, Items.MOSS_BLOCK, Items.GOLDEN_CARROT, Items.BEACON, Items.SPORE_BLOSSOM, Items.CHISELED_QUARTZ_BLOCK, Items.FLOWERING_AZALEA, Items.DRAGON_EGG};

    private Stage.Spot spot;
    /** The ground under him, and the yaw from which the camera sees him first. */
    private Vec3 foot;
    private float seat;
    /** What the camera has to rise by to stay clear of the ground, along its way. */
    private final float[] lift = new float[65];
    private Fx.Pool pool;
    private List<ItemStack> toys;
    private float[] big;
    private int mods;
    private Actor hero;

    public Compiler(float from, float to) { super("compiler", from, to); }

    // ---- before the film ----

    @Override protected void prepare() {
        float best = -1.0e9F;
        for (Stage.Spot s : set.stage.spots) for (int i = 0; i < 24; i++) {
            float score = rate(s, i * 15);
            if (score > best) { best = score; spot = s; seat = i * 15; }
        }
        foot = spot.at();
        for (int i = 0; i < lift.length; i++) {
            Vec3 eye = eye(length * i / (lift.length - 1), 0);
            float need = 0;
            for (int j = 0; j < 9; j++) need = Math.max(need, set.stage.ground(eye.x + j % 3 - 1, eye.z + j / 3 - 1) + 0.8F - (float) eye.y);
            // Over a deck it must not be lower than the planks either.
            if (spot.deck()) need = Math.max(need, (float) (foot.y + 0.5 - eye.y));
            lift[i] = need;
        }
        for (int round = 0; round < 6; round++) for (int i = 0; i < lift.length; i++) {
            float a = lift[Math.max(0, i - 1)], b = lift[Math.min(lift.length - 1, i + 1)];
            lift[i] = Math.max(lift[i], (a + b) / 2);
        }
        pool = new Fx.Pool(set.stage, foot, 8, spot.deck());
        mods = ModList.get().size();
        toys = toys();
        big = new float[toys.size()];
        for (int i = 0; i < big.length; i++) {
            BakedModel m = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(toys.get(i));
            big[i] = m.isGui3d() ? 1.75F : 1.05F;
        }
    }

    /** How well the whole camera move works here. */
    private float rate(Stage.Spot s, float yaw) {
        foot = s.at();
        seat = yaw;
        float score = Math.min(s.radius(), 7) * 0.7F - (s.deck() ? 1.5F : 0);
        Vec3 chest = foot.add(0, 1.6, 0);
        for (int i = 0; i <= 12; i++) {
            Vec3 eye = eye(length * i / 12, 0);
            if (eye.y < set.stage.ground(eye.x, eye.z) + 0.5) score -= 3;
            if (!set.level.getBlockState(BlockPos.containing(eye)).isAir()) score -= 3;
            if (!set.stage.sees(eye, chest) || !set.stage.sees(chest, eye)) score -= 2.5F;
        }
        return score;
    }

    /** One or two things of every mod that has things. The same ones on every computer with the same mods. */
    private List<ItemStack> toys() {
        Map<String, List<Item>> all = new TreeMap<>();
        for (Item i : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(i);
            if (!id.getNamespace().equals("minecraft") && i != Items.AIR) all.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(i);
        }
        List<ItemStack> out = new ArrayList<>();
        for (int round = 0; round < 2; round++) for (var e : all.entrySet()) {
            if (out.size() >= MOST) break;
            // When there are more mods than places, every so many-th is left out.
            if (round == 0 && all.size() > MOST && Math.floorMod(e.getKey().hashCode(), all.size()) >= MOST + 6) continue;
            List<Item> of = e.getValue();
            for (int tries = 0; tries < 6; tries++) {
                Item i = of.get(Math.floorMod(e.getKey().hashCode() * 31 + round * 7919 + tries * 104729, of.size()));
                ItemStack s = picture(i);
                if (s == null || out.stream().anyMatch(o -> o.is(i))) continue;
                out.add(s);
                break;
            }
        }
        for (Item i : PRETTY) if (out.size() < MOST) out.add(new ItemStack(i));
        // Mixed, so blocks and tools of one mod don't stand side by side.
        List<ItemStack> mixed = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) mixed.add(out.get(i * 23 % out.size()));
        return out.size() % 23 == 0 ? out : mixed;
    }

    /** Only things with an ordinary picture: no missing ones, and none that a mod draws by code of its own. */
    private static ItemStack picture(Item i) {
        try {
            ItemStack s = new ItemStack(i);
            var shaper = Minecraft.getInstance().getItemRenderer().getItemModelShaper();
            BakedModel m = shaper.getItemModel(s);
            return s.isEmpty() || m == null || m == shaper.getModelManager().getMissingModel() || m.isCustomRenderer() ? null : s;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    // ---- him ----

    @Override protected void enter() { hero = set.cast.actor("groovy101", false); }

    @Override protected void leave() { hero = null; }

    /** The direction he faces: the camera, a little behind as it moves on. */
    private float facing(float t) { return yaw(t) + 7 * Mth.sin(t * 0.6F) + 6; }

    /** How high he hovers. */
    private float hover(float t) {
        float sit = 0.62F, stand = 0.38F;
        return Mth.lerp(Ease.pop(Ease.span(t, RISE, RISE + 0.7F)), sit, stand) + 0.055F * Mth.sin(t * 1.7F) - 0.12F * Ease.window(t, RISE - 0.35F, RISE - 0.05F, RISE, RISE + 0.25F)
                - 0.16F * Ease.window(t, CALL - 0.4F, CALL - 0.08F, CALL - 0.02F, CALL + 0.2F) + 0.55F * Ease.out(Ease.span(t, CALL, CALL + 0.7F));
    }

    private Vec3 feet(float t) { return foot.add(0, hover(t), 0); }

    /** Turn of both arms at t: right x, y, z, then left x, y, z. Like the game's own: x -1.57 is straight forward, y turns inwards or outwards, z spreads. */
    private static float[] arms(float t) {
        // Typing in the air, each hand for itself.
        float r = tap(t, 0), l = tap(t, 1);
        float[] a = {-1.02F + 0.20F * r, -0.20F, 0.06F, -1.02F + 0.20F * l, 0.20F, -0.06F};
        // The light finds him: hands down, arms crossed.
        a = to(a, new float[]{-0.92F, -0.72F, 0.10F, -0.80F, 0.78F, -0.10F}, Ease.pop(Ease.span(t, FACE + 0.35F, FACE + 0.95F)));
        // Up from the seat with a wide sweep, and then he conducts: two beats to each side.
        float beat = (t - RISE) / 0.55556F, wave = Mth.sin(beat * Mth.PI / 2), small = Mth.sin(beat * Mth.PI);
        a = to(a, new float[]{-1.75F - 0.38F * wave, 0.35F + 0.25F * small, 0.42F + 0.18F * wave, -1.75F + 0.38F * wave, -0.35F + 0.25F * small, -0.42F + 0.18F * wave},
                Ease.pop(Ease.span(t, RISE - 0.05F, RISE + 0.6F)));
        // One toy over each hand. Lifted a little with every beat, like weighing them.
        float weigh = 0.10F * Mth.sin((t - TOYS) * 2.83F), shrug = Ease.window(t, 12.25F, 12.6F, 13.3F, 13.9F);
        a = to(a, new float[]{-1.22F - weigh - 0.28F * shrug, 0.62F + 0.2F * shrug, 0.22F, -1.22F + weigh - 0.28F * shrug, -0.62F - 0.2F * shrug, -0.22F}, Ease.pop(Ease.span(t, TOYS - 0.1F, TOYS + 0.6F)));
        // Down for a moment, then both up; and together.
        a = to(a, new float[]{-0.55F, 0.35F, 0.25F, -0.55F, -0.35F, -0.25F}, Ease.smooth(t, CALL - 0.42F, CALL - 0.06F));
        a = to(a, new float[]{-2.75F, 0.1F, -0.38F, -2.75F, -0.1F, 0.38F}, Ease.pop(Ease.span(t, CALL - 0.02F, CALL + 0.42F)));
        return to(a, new float[]{-2.9F, 0, 0.30F, -2.9F, 0, -0.30F}, Ease.in(Ease.span(t, SNAP - 0.16F, SNAP)));
    }

    /** One finger tap after the other, quick down and slow up. */
    private static float tap(float t, int hand) {
        float k = t * 5.4F + hand * 0.5F;
        int n = Mth.floor(k);
        k -= n;
        return Ease.noise(n, hand) < 0.25F ? 0 : (k < 0.3F ? k / 0.3F : 1 - (k - 0.3F) / 0.7F);
    }

    private static float[] to(float[] a, float[] b, float k) {
        if (k == 0) return a;
        float[] out = new float[a.length];
        for (int i = 0; i < out.length; i++) out[i] = Mth.lerp(k, a[i], b[i]);
        return out;
    }

    /** Where the palm is in the world, worked out the way the game places an arm. */
    private Vec3 palm(float t, boolean right) {
        float[] a = arms(t);
        int o = right ? 0 : 3;
        org.joml.Vector3f v = new org.joml.Vector3f(0, 10.5F, 0).rotateX(a[o]).rotateY(a[o + 1]).rotateZ(a[o + 2]).add(right ? -5 : 5, 2, 0);
        float k = 0.9375F / 16;
        v.set(-v.x * k, (24 - v.y) * k, v.z * k).rotateY((180 - facing(t)) * Mth.DEG_TO_RAD);
        return feet(t).add(v.x, v.y, v.z);
    }

    @Override protected void pose(float t) {
        float yaw = facing(t), sit = 1 - Ease.smooth(t, RISE - 0.1F, RISE + 0.5F);
        hero.put(feet(t), yaw);
        // Over his work first; then he looks up, right into the camera, and a little past it.
        float up = Ease.pop(Ease.span(t, FACE - 0.08F, FACE + 0.4F)), nod = Ease.window(t, FACE + 0.95F, FACE + 1.1F, FACE + 1.1F, FACE + 1.4F);
        float tree = Ease.window(t, 9.0F, 9.4F, 10.3F, 10.8F), house = Ease.window(t, 10.5F, 11.0F, 11.7F, 12.2F), sky = Ease.smooth(t, CALL - 0.1F, CALL + 0.3F);
        float turn = Mth.lerp(up, 0, yaw(t) - yaw) + Mth.sin(t * 1.3F) * 3 * (1 - up) - 38 * tree + 38 * house;
        float pitch = Mth.lerp(up, 34, -2) + 9 * nod + 6 * (tree + house) - 38 * sky + (t > RISE && t < TOYS ? 4 * Mth.sin((t - RISE) / 0.55556F * Mth.PI) : 0);
        hero.look(yaw + Mth.clamp(turn, -60, 60) * (1 - sky), pitch);
        float[] a = arms(t);
        // Drawn below with the light of his toys instead of the night's.
        hero.setInvisible(true);
        hero.gesture(m -> act(m, a, sit, t));
    }

    private static void act(PlayerModel<?> m, float[] a, float sit, float t) {
        m.rightArm.xRot = a[0]; m.rightArm.yRot = a[1]; m.rightArm.zRot = a[2];
        m.leftArm.xRot = a[3]; m.leftArm.yRot = a[4]; m.leftArm.zRot = a[5];
        // Shoulders go up with raised arms.
        m.rightArm.y = 2 - 1.2F * Ease.clamp((-a[0] - 1.6F) / 1.2F);
        m.leftArm.y = 2 - 1.2F * Ease.clamp((-a[3] - 1.6F) / 1.2F);
        float dangle = 0.10F * Mth.sin(t * 1.9F), call = Ease.window(t, CALL, CALL + 0.4F, SNAP + 0.3F, SNAP + 0.6F);
        m.rightLeg.xRot = Mth.lerp(sit, 0.12F + dangle + 0.35F * call, -1.45F);
        m.leftLeg.xRot = Mth.lerp(sit, -0.04F - dangle - 0.15F * call, -1.45F);
        m.rightLeg.yRot = Mth.lerp(sit, 0.05F, 0.42F);
        m.leftLeg.yRot = Mth.lerp(sit, -0.05F, -0.42F);
        m.rightLeg.zRot = 0.06F * (1 - sit);
        m.leftLeg.zRot = -0.06F * (1 - sit);
    }

    // ---- the camera ----

    /** Slowly around him all the time. */
    private float yaw(float t) { return seat + 4.6F * t + 10 * Ease.glide(t / length); }

    private static float distance(float t) {
        float d = Mth.lerp(Ease.smooth(t, -0.6F, 3.3F), 7.6F, 3.7F);
        d = Mth.lerp(Ease.smooth(t, 3.9F, 6.6F), d, 7.4F);
        d = Mth.lerp(Ease.smooth(t, 8.0F, 10.6F), d, 4.5F);
        return d - 0.05F * Math.max(0, t - 9) + 0.9F * Ease.smooth(t, CALL - 0.5F, CALL + 1.2F);
    }

    private Vec3 eye(float t, float up) {
        float high = Mth.lerp(Ease.smooth(t, 0, 3), 2.7F, 1.95F);
        high = Mth.lerp(Ease.smooth(t, 3.9F, 6.6F), high, 1.2F);
        high = Mth.lerp(Ease.smooth(t, 8, 10.6F), high, 1.9F) - 0.7F * Ease.smooth(t, CALL - 0.6F, CALL + 0.7F);
        return Rail.around(foot, yaw(t), distance(t), high + up);
    }

    @Override protected View camera(float t) {
        float f = Ease.clamp(t / length) * (lift.length - 1);
        int i = Math.min((int) f, lift.length - 2);
        Vec3 eye = eye(t, Mth.lerp(f - i, lift[i], lift[i + 1]));
        // At his face for the name card (he stands left of the middle then), at the middle of everything while it plays.
        float high = Mth.lerp(Ease.smooth(t, 0, 3), 1.75F, 1.95F);
        high = Mth.lerp(Ease.smooth(t, 3.9F, 6.6F), high, 2.05F);
        high = Mth.lerp(Ease.smooth(t, 8, 10.6F), high, 1.72F) + 0.95F * Ease.smooth(t, CALL - 0.3F, CALL + 0.8F);
        float aside = 0.95F * Ease.window(t, 0.4F, 2.6F, 4.0F, 6.0F), a = yaw(t) * Mth.DEG_TO_RAD;
        // The camera looks along -(direction to it), its right is this:
        Vec3 right = new Vec3(Math.cos(a), 0, Math.sin(a));
        return View.at(eye, foot.add(right.scale(aside)).add(0, high, 0), 0, 48).breathe(t, 0.8F);
    }

    // ---- the toys ----

    /** Place, size, and how bright. */
    private record Toy(Vec3 at, float size, float lit) {}

    private static float awake(int i) { return 0.25F + 1.95F * (float) Math.pow(Ease.noise(i, 40), 0.8); }

    private Toy toy(int i, float t) {
        int n = toys.size();
        float a = Ease.noise(i, 41), b = Ease.noise(i, 42), c = Ease.noise(i, 43), wake = awake(i);
        // Fireflies over the grass, each with a slow loop of its own.
        float w = a * Mth.TWO_PI + t * 0.11F, far = 2.6F + 3.6F * b;
        Vec3 p = foot.add(Mth.cos(w) * far + 0.4 * Mth.sin(t * 0.9F + c * 9), 0.7 + 2.5 * c + 0.25 * Mth.sin(t * 1.2F + a * 9), Mth.sin(w) * far + 0.4 * Mth.cos(t * 0.8F + b * 9));
        // Two rings, one inside the other, turning against each other.
        boolean inner = i % 5 < 2;
        int place = inner ? i / 5 * 2 + i % 5 : i / 5 * 3 + i % 5 - 2, of = inner ? (n + 3) / 5 + (n + 4) / 5 : n - (n + 3) / 5 - (n + 4) / 5;
        p = p.lerp(ring(place / (float) of, inner, t), Ease.smooth(t, wake + 0.15F, wake + 1.5F));
        float size = 1;
        // The rings close to a globe around him.
        float k = Ease.smooth(t, RISE + 0.1F + 0.9F * a, RISE + 1.3F + 0.9F * a);
        if (k > 0) p = swing(p, globe(i, n, t), k, a);
        // And the globe falls apart into two things, one over each hand.
        k = Ease.pop(Ease.span(t, TOYS - 0.55F + 0.7F * b, TOYS + 0.35F + 0.7F * b));
        if (k > 0) {
            boolean right = i % 2 == 0;
            p = swing(p, palm(t, right).add(0, 0.10, 0).add((right ? tree(i / 2, (n + 1) / 2, t) : house(i / 2, n / 2, t))), k, b);
            size = Mth.lerp(k, size, 0.52F);
        }
        // Everything back into one point between his raised hands.
        k = Ease.in(Ease.span(t, CALL + 0.02F + 0.22F * c, SNAP - 0.12F + 0.1F * c));
        if (k > 0) {
            Vec3 to = point(t);
            Vec3 d = p.subtract(to);
            float turn = k * 3.4F, x = Mth.cos(turn), y = Mth.sin(turn);
            p = to.add(new Vec3(d.x * x - d.z * y, d.y, d.x * y + d.z * x).scale(1 - k));
            size *= 1 - 0.75F * k;
        }
        float pop = Ease.pop(Ease.span(t, wake, wake + 0.45F));
        return new Toy(p, size * pop * (t < SNAP ? 1 : 0), Ease.span(t, wake, wake + 0.12F));
    }

    /** Not in a straight line, but with a swing around him. */
    private Vec3 swing(Vec3 a, Vec3 b, float k, float side) {
        float bow = Mth.sin(Ease.clamp(k) * Mth.PI) * (0.5F + 0.7F * side);
        Vec3 d = a.subtract(foot);
        return a.lerp(b, k).add(-d.z * 0.25 * bow, 0.35 * bow, d.x * 0.25 * bow);
    }

    private Vec3 ring(float k, boolean inner, float t) {
        float a = k * Mth.TWO_PI + (inner ? 0.62F : -0.40F) * t, r = inner ? 2.05F : 3.05F, tilt = inner ? 0.30F : -0.22F;
        float x = Mth.cos(a) * r, z = Mth.sin(a) * r;
        return foot.add(x, 1.35 + (inner ? x : z) * tilt + 0.09 * Mth.sin(a * 3 + t * 2), z);
    }

    private Vec3 globe(int i, int n, float t) {
        float v = 1 - 2 * (i + 0.5F) / n, flat = Mth.sqrt(1 - v * v), a = i * 2.39996F + t * 0.55F;
        // It breathes with the bar.
        float r = 2.35F + 0.14F * Mth.sin((t - RISE) / 2.2222F * Mth.TWO_PI);
        return foot.add(Mth.cos(a) * flat * r, 1.75 + v * r * 0.96, Mth.sin(a) * flat * r);
    }

    private static Vec3 spin(double x, double y, double z, float a) { return new Vec3(x * Mth.cos(a) - z * Mth.sin(a), y, x * Mth.sin(a) + z * Mth.cos(a)); }

    private static Vec3 tree(int i, int n, float t) {
        int trunk = n / 5;
        if (i < trunk) return spin(0.05 * ((i & 1) * 2 - 1), 0.02 + i * 0.115, 0, t * 0.8F);
        int m = n - trunk;
        float v = 1 - 2 * (i - trunk + 0.5F) / m, flat = Mth.sqrt(1 - v * v), a = (i - trunk) * 2.39996F;
        return spin(Mth.cos(a) * flat * 0.42, 0.02 + trunk * 0.115 + 0.30 + v * 0.36, Mth.sin(a) * flat * 0.42, t * 0.8F);
    }

    /** Four walls and a roof. */
    private static Vec3 house(int i, int n, float t) {
        int roof = n * 3 / 7, wall = n - roof;
        if (i < wall) {
            int side = i % 4, step = i / 4 % 2, level = i / 8;
            double x = step == 0 ? -0.32 : 0, z = -0.32;
            return spin(side == 0 ? x : side == 1 ? -z : side == 2 ? -x : z, 0.02 + level * 0.235, side == 0 ? z : side == 1 ? x : side == 2 ? -z : -x, -t * 0.7F);
        }
        i -= wall;
        int row = i % 3, along = i / 3, rows = (roof + 2) / 3;
        return spin((row - 1) * 0.27, 0.02 + ((wall - 1) / 8 + 1) * 0.235 + (row == 1 ? 0.24 : 0.02), (along / (double) Math.max(1, rows - 1) - 0.5) * 0.78, -t * 0.7F);
    }

    /** Between his raised hands. */
    private Vec3 point(float t) { return palm(t, true).add(palm(t, false)).scale(0.5).add(0, 0.34, 0); }

    /** The light of all toys together, 0 to 1. */
    private static float shine(float t) { return Ease.smooth(t, 0.4F, 2.5F) * (1 - 0.35F * Ease.smooth(t, CALL, SNAP)); }

    @Override protected void draw(WorldDraw w, float t) {
        Deck.draw(w, spot);
        if (w.solid()) solid(w, t); else light(w, t);
    }

    private void solid(WorldDraw w, float t) {
        if (hero == null) return;
        float face = Math.max(0.12F * Ease.smooth(t, 0.2F, 1.6F), Ease.smooth(t, FACE - 0.12F, FACE + 0.35F)), dark = Ease.smooth(t, SNAP, SNAP + 0.1F);
        int light = Math.max(2, Math.round(15 * face * (1 - dark))) << 4 | 4 << 20;
        PoseStack pose = w.pose();
        Vec3 at = feet(t);
        // A soft body: it stretches when he shoots up and gives when he lands.
        float stretch = 1 + 0.07F * Ease.window(t, RISE, RISE + 0.12F, RISE + 0.12F, RISE + 0.5F) - 0.06F * Ease.window(t, RISE - 0.35F, RISE - 0.05F, RISE - 0.05F, RISE + 0.1F)
                + 0.09F * Ease.window(t, CALL, CALL + 0.15F, CALL + 0.15F, CALL + 0.6F) - 0.07F * Ease.window(t, CALL - 0.4F, CALL - 0.06F, CALL - 0.06F, CALL + 0.08F);
        pose.pushPose();
        pose.translate(at.x - w.cam().x, at.y - w.cam().y, at.z - w.cam().z);
        pose.scale(1 / Mth.sqrt(stretch), stretch, 1 / Mth.sqrt(stretch));
        hero.setInvisible(false);
        try {
            Minecraft.getInstance().getEntityRenderDispatcher().render(hero, 0, 0, 0, hero.getYRot(), 1, pose, w.buffers(), light);
        } finally {
            hero.setInvisible(true);
            pose.popPose();
        }
        var items = Minecraft.getInstance().getItemRenderer();
        for (int i = 0; i < toys.size(); i++) {
            ItemStack s = toys.get(i);
            if (s.isEmpty() || t < awake(i)) continue;
            Toy toy = toy(i, t);
            if (toy.size < 0.02F) continue;
            // A fresh pose each time: if a mod's item fails halfway, nothing is left behind.
            PoseStack p = new PoseStack();
            p.last().pose().set(pose.last().pose());
            p.last().normal().set(pose.last().normal());
            p.translate(toy.at.x - w.cam().x, toy.at.y - w.cam().y, toy.at.z - w.cam().z);
            p.mulPose(Axis.YP.rotation(t * (0.9F + 0.6F * Ease.noise(i, 44)) + i));
            p.mulPose(Axis.XP.rotation(0.22F * Mth.sin(t * 1.4F + i)));
            float size = toy.size * big[i];
            p.scale(size, size, size);
            // The game shows things on the ground a little above their place.
            p.translate(0, -0.14, 0);
            try {
                items.renderStatic(s, ItemDisplayContext.GROUND, 15728880, OverlayTexture.NO_OVERLAY, p, w.buffers(), w.level(), 0);
            } catch (RuntimeException | LinkageError e) {
                toys.set(i, ItemStack.EMPTY);
            }
        }
    }

    private void light(WorldDraw w, float t) {
        float shine = shine(t), out = 1 - Ease.smooth(t, SNAP, SNAP + 0.12F), beat = (float) Math.pow(0.5 + 0.5 * Math.cos((t - FACE) / 0.55556 * Math.PI * 2), 4);
        Vec3 mid = foot.add(0, 1.5, 0);
        pool.draw(w, 0xFFD9A0, 3.6F * shine * out);
        Vec3 away = mid.subtract(w.cam()).normalize();
        // Behind him, so that a black suit stands out against it.
        Fx.glow(w, mid.add(away.scale(1.6)), 3.4F, 0xF0902C, 0.42F * shine * out);
        Fx.glow(w, mid.add(away.scale(1.2)), 1.7F, 0xFFD890, (0.30F + 0.06F * beat) * shine * out);
        // Star dust turning with the rings; gone once they have become a globe.
        float dust = Ease.smooth(t, 0.2F, 2.4F) * (1 - 0.75F * Ease.smooth(t, TOYS - 1, TOYS + 0.5F)) * (1 - Ease.smooth(t, CALL, SNAP));
        for (int i = 0; i < 170 && dust > 0; i++) {
            float a = Ease.noise(i, 50), b = Ease.noise(i, 51), c = Ease.noise(i, 52), r = 1.5F + 3.6F * (float) Math.sqrt(a);
            // Two arms, wound up more the further out they are.
            float angle = (i & 1) * Mth.PI + r * 0.95F + (b - 0.5F) * 1.2F - t * (1.25F / r + 0.12F);
            Vec3 p = foot.add(Mth.cos(angle) * r, 1.2 + (c - 0.5) * 0.5 * (4.2 - r * 0.7) + Mth.sin(angle) * r * 0.12, Mth.sin(angle) * r);
            Fx.glow(w, p, 0.05F + 0.07F * b * b, i % 3 == 0 ? 0xFFF0D0 : i % 3 == 1 ? 0xFFB650 : 0xFF9FC4, dust * (0.35F + 0.4F * Mth.sin(t * (2 + 3 * c) + i)));
        }
        for (int i = 0; i < toys.size(); i++) {
            float wake = awake(i);
            Toy toy = toy(i, t);
            if (t < wake + 0.2F) {
                // Not awake yet: a small light that comes and goes.
                float blink = 0.35F + 0.65F * Ease.smooth(0.5F + 0.5F * Mth.sin(t * 3.1F + i * 1.7F));
                Fx.glow(w, toy.at, 0.16F, 0xFFD27A, blink * Ease.smooth(t, 0, 0.4F) * (1 - Ease.span(t, wake, wake + 0.2F)));
            }
            if (t < wake) continue;
            float flash = 1 - Ease.span(t, wake, wake + 0.5F);
            Fx.glow(w, toy.at, (0.42F + 0.5F * flash) * Math.max(0.55F, toy.size), i % 4 == 0 ? 0xFFC0D8 : 0xFFC468, (0.22F + 0.7F * flash * flash) * toy.lit * out);
            // The faster it flies, the longer the light behind it.
            for (int tail = 1; tail <= 3; tail++) {
                Vec3 was = toy(i, t - tail * 0.035F).at;
                float far = (float) was.distanceTo(toy.at);
                if (far > 0.07F * tail) Fx.glow(w, was, 0.17F * (1 - tail * 0.2F), 0xFFB347, Math.min(0.4F, far * 0.9F) * (1 - tail * 0.22F) * out);
            }
        }
        // Keys of light under his fingers.
        float keys = Ease.window(t, 0.1F, 0.8F, FACE + 0.3F, FACE + 0.8F);
        if (keys > 0) {
            float yaw = facing(t);
            for (int i = 0; i < 14; i++) {
                int row = i / 7;
                Vec3 p = Rail.around(feet(t), yaw + (i % 7 - 3) * (13 - row * 2), 0.78 + row * 0.14, 0.98 - row * 0.05);
                float hit = tap(t, i % 7 < 3 ? 1 : 0) * (Ease.noise(Mth.floor(t * 5.4F), i) > 0.72F ? 1 : 0);
                Fx.glow(w, p, 0.10F + 0.08F * hit, 0x8FE6FF, keys * (0.45F + 0.55F * hit));
            }
        }
        // He conducts with light at his fingertips.
        float hands = Ease.window(t, RISE, RISE + 0.5F, SNAP - 0.1F, SNAP);
        for (int side = 0; side < 2 && hands > 0; side++) Fx.glow(w, palm(t, side == 0), 0.30F, 0xFFDC96, 0.5F * hands);
        // One point, too bright to look at. Then nothing.
        float gather = Ease.smooth(t, CALL + 0.25F, SNAP - 0.05F) * (1 - Ease.smooth(t, SNAP + 0.04F, SNAP + 0.3F));
        if (gather > 0) {
            Vec3 p = point(t);
            float burst = Ease.window(t, SNAP - 0.08F, SNAP, SNAP + 0.02F, SNAP + 0.2F);
            Fx.glow(w, p, 0.35F + 0.5F * gather + 2.6F * burst, 0xFFE2A8, gather);
            Fx.glow(w, p, 0.16F + 0.22F * gather, 0xFFFFFF, gather);
            Fx.glow(w, p, 2.4F * gather, 0xF2A03A, 0.35F * gather);
        }
    }

    // ---- the picture ----

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.card(g, Component.translatable("skm4intro.compiler.name"), Component.translatable("skm4intro.compiler.role"), t, FACE, 4.95F, true, width, height);
        int count = Math.max(1, Math.round(mods * Ease.out(Ease.span(t, 5.0F, 6.7F))));
        Titles.word(g, Component.translatable("skm4intro.compiler.1", String.valueOf(count)), t, 5.0F, 8.65F, width, height);
        Titles.speech(g, Component.translatable("skm4intro.compiler.name"), Component.translatable("skm4intro.compiler.2"), t, 9.62F, 14.45F, width, height);
    }

    /** Midnight: the moon stands high, the stars move just enough to notice. */
    @Override protected float sun(float t) { return 17100 + t * 22; }

    @Override protected Look.Grade grade(float t) {
        float shine = shine(t), snap = Ease.window(t, SNAP - 0.1F, SNAP, SNAP, SNAP + 0.1F);
        // Close to him the land behind turns soft; wide pictures stay sharp for the stars.
        float close = Math.max(Ease.window(t, 1.2F, 2.8F, 4.0F, 5.4F), Ease.window(t, 9.2F, 10.8F, CALL - 0.4F, CALL + 0.5F));
        float dark = Math.max(1 - Ease.smooth(t, 0, 0.9F), Ease.smooth(t, SNAP + 0.03F, SNAP + 0.17F));
        return new Look.Grade(Mth.lerp(shine, -0.6F, 0.22F), 1 + 0.35F * snap, 0.75F + 0.6F * snap, 0.8F, 0, 0, 0, 0).focus(distance(t) + 0.6F, 0.75F * close).fade(dark, 0x000000);
    }
}
