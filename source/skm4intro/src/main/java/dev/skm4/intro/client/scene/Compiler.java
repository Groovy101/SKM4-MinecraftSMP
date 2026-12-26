package dev.skm4.intro.client.scene;

import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Lit;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * Night. Somebody hovers in the dark and works; the mods light up around him one by one, and he plays them like an orchestra.
 * He never shows himself: a black figure with an edge of light, and now and then a glimpse of something that those who know him will know.
 * Four shots, cut on the bars: over his shoulder, small under a sphere of things, beside his hand, behind him to the end.
 */
public final class Compiler extends Scene {
    private static final int MOST = 56, HOUSE = 28;
    /** Bar lines: the light comes up, he rises, tree and house, behind him again, both hands up. */
    private static final float FACE = 2.22F, RISE = 4.44F, TOYS = 8.89F, BACK = 11.11F, CALL = 14.8F, SNAP = 15.62F;
    /** A hand to the crown and a nod over the shoulder: a friend after all. */
    private static final float TIP = 13.33F;
    /** The things in the air are this big, in blocks. */
    private static final float CUBE = 0.4375F, FLAT = 0.525F;
    private static final Item[] PRETTY = {Items.DIAMOND_PICKAXE, Items.GRASS_BLOCK, Items.ENDER_EYE, Items.CAKE, Items.CRAFTING_TABLE, Items.AMETHYST_CLUSTER, Items.ELYTRA, Items.REDSTONE_LAMP,
            Items.GOLDEN_APPLE, Items.BOOKSHELF, Items.TRIDENT, Items.CHERRY_LEAVES, Items.SPYGLASS, Items.TNT, Items.NETHERITE_SWORD, Items.SEA_LANTERN, Items.PUMPKIN_PIE, Items.PISTON,
            Items.MUSIC_DISC_PIGSTEP, Items.JACK_O_LANTERN, Items.TOTEM_OF_UNDYING, Items.TARGET, Items.EMERALD, Items.HONEY_BLOCK, Items.BOW, Items.BEE_NEST, Items.LANTERN, Items.ENCHANTING_TABLE,
            Items.FIREWORK_ROCKET, Items.GLOWSTONE, Items.CLOCK, Items.OBSERVER, Items.NETHER_STAR, Items.MELON, Items.BREWING_STAND, Items.COPPER_BLOCK, Items.HEART_OF_THE_SEA, Items.BLUE_ICE,
            Items.COOKIE, Items.CARVED_PUMPKIN, Items.SADDLE, Items.PINK_GLAZED_TERRACOTTA, Items.ENCHANTED_BOOK, Items.WARPED_NYLIUM, Items.RABBIT_STEW, Items.LODESTONE, Items.AXOLOTL_BUCKET,
            Items.SHROOMLIGHT, Items.COMPASS, Items.MOSS_BLOCK, Items.GOLDEN_CARROT, Items.BEACON, Items.SPORE_BLOSSOM, Items.CHISELED_QUARTZ_BLOCK, Items.FLOWERING_AZALEA, Items.DRAGON_EGG};

    /** The place under his feet: on open land the ground, elsewhere just above the trees or the water. And the yaw from which the camera sees him first. */
    private Vec3 foot;
    private float seat;
    private Fx.Pool pool;
    /** The first half are things for a house, so blocks as far as there are any. */
    private List<ItemStack> toys;
    private boolean[] block;
    /** Scale that makes all of them the same size, and the middle of each at its own scale. */
    private float[] fit;
    private Vec3[] centre;
    private Lit lit;
    private int mods;
    private static final ItemStack LOG = new ItemStack(Items.OAK_LOG), STAR = new ItemStack(Items.NETHER_STAR);
    private Actor hero;

    public Compiler(float from, float to) {
        super("compiler", from, to);
        // Typing in the dark, and things waking up.
        for (int i = 0; i < 14; i++) { int n = i; cue(0.35F + i * 0.13F + 0.05F * Ease.noise(i, 70), () -> Score.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F + 0.3F * Ease.noise(n, 71), 0.07F)); }
        cue(FACE, () -> Score.sound(SoundEvents.BEACON_ACTIVATE, 1.3F, 0.5F));
        cue(RISE, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 0.8F));
        cue(TOYS, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F));
        // Something bright falls past him.
        cue(4.65F, () -> Score.sound(SoundEvents.AMETHYST_CLUSTER_HIT, 1.5F, 0.6F));
        cue(TIP + 0.4F, () -> Score.sound(SoundEvents.ARMOR_EQUIP_GOLD.value(), 1.3F, 0.35F));
        cue(CALL, () -> Score.sound(SoundEvents.BEACON_POWER_SELECT, 1.4F, 0.6F));
        cue(SNAP, () -> { Score.sound(SoundEvents.PLAYER_ATTACK_CRIT, 0.6F, 0.8F); Score.sound(SoundEvents.BEACON_DEACTIVATE, 1.5F, 0.4F); });
    }

    // ---- before the film ----

    @Override protected void prepare() {
        float best = -1.0e9F, turn = 0;
        Vec3 where = set.stage.heart;
        for (Stage.Spot s : set.stage.spots) for (int i = 0; i < 24; i++) {
            float y = height(s, i * 15), ground = set.stage.ground(s.at().x, s.at().z), score = Math.min(s.radius(), 8) * 0.3F - Math.min(20, y - ground) * 0.2F - walls(y) * 0.45F;
            if (score <= best) continue;
            best = score;
            where = new Vec3(s.at().x, y, s.at().z);
            turn = i * 15;
        }
        foot = where;
        seat = turn;
        pool = new Fx.Pool(set.stage, foot, 9);
        mods = ModList.get().size();
        toys = toys();
        block = new boolean[toys.size()];
        fit = new float[block.length];
        centre = new Vec3[block.length];
        for (int i = 0; i < block.length; i++) {
            block[i] = solid(toys.get(i));
            float[] b = box(toys.get(i));
            if (b == null) b = new float[] {0, 0.125F, 0, 0.5F};
            fit[i] = (block[i] ? CUBE : FLAT) / b[3];
            centre[i] = new Vec3(b[0], b[1], b[2]);
        }
    }

    /** How high he has to be here, so that nothing stands between him and the camera all the way around. */
    private float height(Stage.Spot s, float yaw) {
        foot = new Vec3(s.at().x, 0, s.at().z);
        seat = yaw;
        float y = set.stage.ground(foot.x, foot.z);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) y = Math.max(y, set.stage.top(foot.x + x, foot.z + z) - 0.1F);
        Vec3 chest = foot.add(0, 1.3, 0);
        for (int i = 0; i <= 24; i++) {
            Vec3 eye = eye(length * i / 24);
            for (int j = 0; j < 9; j++) y = Math.max(y, set.stage.top(eye.x + j % 3 - 1, eye.z + j / 3 - 1) + 0.6F - (float) eye.y);
            for (int j = 1; j < 4; j++) {
                Vec3 p = chest.lerp(eye, j / 4F);
                y = Math.max(y, set.stage.top(p.x, p.z) + 0.2F - (float) p.y);
            }
        }
        return y;
    }

    /** What stands high behind him, seen from the camera: stars are better there than a slope or a wood. */
    private float walls(float y) {
        float n = 0;
        for (int i = 0; i <= 4; i++) for (int far = 9; far <= 27; far += 6) {
            Vec3 p = Rail.around(foot, angle(length * i / 4) + 180, far, 0);
            n += Ease.clamp((set.stage.top(p.x, p.z) - y - 0.5F - far * 0.08F) / 5);
        }
        return n;
    }

    private static boolean solid(ItemStack s) { return Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(s).isGui3d(); }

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
        // Mixed, so things of one mod don't stand side by side.
        out.sort(Comparator.comparingInt(s -> (BuiltInRegistries.ITEM.getKey(s.getItem()).toString().hashCode() * 0x9E3779B9) >>> 8));
        List<ItemStack> house = new ArrayList<>(), rest = new ArrayList<>();
        for (ItemStack s : out) (solid(s) && house.size() < HOUSE ? house : rest).add(s);
        while (house.size() < Math.min(HOUSE, out.size() / 2)) house.add(rest.removeFirst());
        house.addAll(rest);
        return house;
    }

    /** Only things with an ordinary picture: no missing ones, none that a mod draws by code of its own, and no giants. */
    private static ItemStack picture(Item i) {
        try {
            ItemStack s = new ItemStack(i);
            var shaper = Minecraft.getInstance().getItemRenderer().getItemModelShaper();
            BakedModel m = shaper.getItemModel(s);
            if (s.isEmpty() || m == null || m == shaper.getModelManager().getMissingModel() || m.isCustomRenderer() || broken(m) || broken(Minecraft.getInstance().getItemRenderer().getModel(s, null, null, 0))) return null;
            float[] b = box(s);
            return b == null || b[4] > 3 ? null : s;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Some mods forgot a texture. Such a thing has the game's pink and black squares on it. */
    private static boolean broken(BakedModel m) {
        var none = net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
        for (int i = 0; i <= 6; i++) for (var q : m.getQuads(null, i == 6 ? null : net.minecraft.core.Direction.from3DDataValue(i), net.minecraft.util.RandomSource.create(1))) if (q.getSprite().contents().name().equals(none)) return true;
        return false;
    }

    /** What the thing takes up when it lies on the ground: its middle, its longest side, and that side as the model was made. null: there is nothing to see. */
    private static float[] box(ItemStack s) {
        var items = Minecraft.getInstance().getItemRenderer();
        // The game has a second model for some things in a hand (trident, spyglass), on the ground it is the plain one.
        float[] b = box(items.getModel(s, null, null, 0));
        return b == null ? box(items.getItemModelShaper().getItemModel(s)) : b;
    }

    private static float[] box(BakedModel of) {
        PoseStack pose = new PoseStack();
        BakedModel m = of.applyTransform(ItemDisplayContext.GROUND, pose, false);
        pose.translate(-0.5F, -0.5F, -0.5F);
        float[] lo = {9e9F, 9e9F, 9e9F, 9e9F, 9e9F, 9e9F}, hi = {-9e9F, -9e9F, -9e9F, -9e9F, -9e9F, -9e9F};
        var random = net.minecraft.util.RandomSource.create(42);
        for (int d = 0; d < 7; d++) for (var q : m.getQuads(null, d < 6 ? net.minecraft.core.Direction.from3DDataValue(d) : null, random)) {
            int[] raw = q.getVertices();
            for (int i = 0; i < 4; i++) {
                int at = i * raw.length / 4;
                var v = new org.joml.Vector3f(Float.intBitsToFloat(raw[at]), Float.intBitsToFloat(raw[at + 1]), Float.intBitsToFloat(raw[at + 2]));
                var p = pose.last().pose().transformPosition(v, new org.joml.Vector3f());
                float[] all = {p.x, p.y, p.z, v.x, v.y, v.z};
                for (int j = 0; j < 6; j++) { lo[j] = Math.min(lo[j], all[j]); hi[j] = Math.max(hi[j], all[j]); }
            }
        }
        float now = 0, made = 0;
        for (int j = 0; j < 3; j++) { now = Math.max(now, hi[j] - lo[j]); made = Math.max(made, hi[j + 3] - lo[j + 3]); }
        return now < 0.01F ? null : new float[] {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2, now, made};
    }

    // ---- him ----

    @Override protected void enter() {
        hero = set.cast.actor("stranger", false);
        lit = new Lit("stranger");
    }

    @Override protected void leave() {
        hero = null;
        if (lit != null) lit.close();
        lit = null;
    }

    /** The direction of his body. The camera goes around him, he stays. */
    private float facing(float t) { return seat + 4 * Mth.sin(t * 0.5F); }

    /** How high he hovers. */
    private float hover(float t) {
        float sit = 0.62F, stand = 0.38F;
        return Mth.lerp(Ease.pop(Ease.span(t, RISE, RISE + 0.7F)), sit, stand) + 0.055F * Mth.sin(t * 1.7F) - 0.12F * Ease.window(t, RISE - 0.35F, RISE - 0.05F, RISE, RISE + 0.25F)
                - 0.16F * Ease.window(t, CALL - 0.4F, CALL - 0.08F, CALL - 0.02F, CALL + 0.2F) + 0.55F * Ease.out(Ease.span(t, CALL, CALL + 0.7F));
    }

    private Vec3 feet(float t) { return foot.add(0, hover(t), 0); }

    /** How far the hand is at the crown. */
    private static float tip(float t) { return Ease.window(t, TIP, TIP + 0.4F, TIP + 0.75F, TIP + 1.1F); }

    /** Turn of both arms at t: right x, y, z, then left x, y, z. Like the game's own: x -1.57 is straight forward, y turns inwards or outwards, z spreads. */
    private static float[] arms(float t, boolean tip) {
        // Typing in the air, each hand for itself.
        float r = tap(t, 0), l = tap(t, 1);
        float[] a = {-1.02F + 0.20F * r, -0.20F, 0.06F, -1.02F + 0.20F * l, 0.20F, -0.06F};
        // Enough for now: hands down, arms crossed.
        a = to(a, new float[]{-0.92F, -0.72F, 0.10F, -0.80F, 0.78F, -0.10F}, Ease.pop(Ease.span(t, FACE + 0.9F, FACE + 1.5F)));
        // Up from the seat with a wide sweep, and then he conducts: two beats to each side.
        float beat = (t - RISE) / 0.55556F, wave = Mth.sin(beat * Mth.PI / 2), small = Mth.sin(beat * Mth.PI);
        a = to(a, new float[]{-1.75F - 0.38F * wave, 0.35F + 0.25F * small, 0.42F + 0.18F * wave, -1.75F + 0.38F * wave, -0.35F + 0.25F * small, -0.42F + 0.18F * wave},
                Ease.pop(Ease.span(t, RISE - 0.05F, RISE + 0.6F)));
        // One toy over each hand. Lifted a little with every beat, like weighing them.
        float weigh = 0.10F * Mth.sin((t - TOYS) * 2.83F), shrug = Ease.window(t, 12.25F, 12.6F, 13.3F, 13.9F);
        a = to(a, new float[]{-1.18F - weigh - 0.25F * shrug, 0.95F + 0.2F * shrug, 0.15F, -1.18F + weigh - 0.25F * shrug, -0.95F - 0.2F * shrug, -0.15F}, Ease.pop(Ease.span(t, TOYS - 0.1F, TOYS + 0.6F)));
        if (tip) a = to(a, new float[]{-2.42F, -0.46F, -0.06F, a[3], a[4], a[5]}, tip(t));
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
    private Vec3 palm(float t, boolean right) { return palm(t, right, true); }

    private Vec3 palm(float t, boolean right, boolean tip) {
        float[] a = arms(t, tip);
        int o = right ? 0 : 3;
        org.joml.Vector3f v = new org.joml.Vector3f(0, 10.5F, 0).rotateX(a[o]).rotateY(a[o + 1]).rotateZ(a[o + 2]).add(right ? -5 : 5, 2, 0);
        float k = 0.9375F / 16;
        v.set(-v.x * k, (24 - v.y) * k, v.z * k).rotateY((180 - facing(t)) * Mth.DEG_TO_RAD);
        return feet(t).add(v.x, v.y, v.z);
    }

    @Override protected void pose(float t) {
        float yaw = facing(t), sit = 1 - Ease.smooth(t, RISE - 0.1F, RISE + 0.5F);
        hero.put(feet(t), yaw);
        // Over his work; up to the lights, away from the camera; to the tree, to the house, back over his shoulder, and into the sky.
        float up = Ease.smooth(t, 2.4F, 3.3F), play = Ease.smooth(t, RISE - 0.1F, RISE + 0.6F), tree = Ease.window(t, TOYS - 0.2F, TOYS + 0.3F, 10.6F, 11.2F), house = Ease.window(t, 11.2F, 11.7F, 12.7F, 13.2F), back = Ease.window(t, TIP - 0.05F, TIP + 0.4F, TIP + 0.85F, CALL - 0.05F), sky = Ease.smooth(t, CALL - 0.1F, CALL + 0.3F);
        float beat = (t - RISE) / 0.55556F * Mth.PI, nod = Ease.window(t, TIP + 0.35F, TIP + 0.6F, TIP + 0.65F, TIP + 0.95F);
        float turn = -14 * up * (1 - play) + 16 * play * (1 - Ease.smooth(t, TOYS - 0.3F, TOYS)) * Mth.sin(beat / 4) + 44 * tree - 62 * house + 60 * back;
        float pitch = Mth.lerp(up, 32, -8) + (t > RISE && t < TOYS ? 5 * Mth.sin(beat) - 6 : 0) + 12 * tree + 8 * house + 6 * back + 15 * nod - 36 * sky;
        hero.look(yaw + turn * (1 - sky), pitch);
        float[] a = arms(t, true);
        // Drawn below, lit by hand.
        hero.setInvisible(true);
        hero.gesture(m -> act(m, a, sit, t));
    }

    /** Where his hands work: 1 on his left, -1 on his right. */
    private static float aside(float t) { return Ease.window(t, TOYS - 0.2F, TOYS + 0.4F, 10.6F, 11.2F) - Ease.window(t, 11.2F, 11.8F, 12.7F, 13.3F) + 0.8F * Ease.window(t, TIP - 0.05F, TIP + 0.45F, TIP + 0.85F, CALL - 0.05F); }

    private static void act(PlayerModel<?> m, float[] a, float sit, float t) {
        m.rightArm.xRot = a[0]; m.rightArm.yRot = a[1]; m.rightArm.zRot = a[2];
        m.leftArm.xRot = a[3]; m.leftArm.yRot = a[4]; m.leftArm.zRot = a[5];
        // Shoulders go up with raised arms.
        m.rightArm.y = 2 - 1.2F * Ease.clamp((-a[0] - 1.6F) / 1.2F);
        m.leftArm.y = 2 - 1.2F * Ease.clamp((-a[3] - 1.6F) / 1.2F);
        // The chest goes with the hands, but the shoulders stay, or the hands would leave their work. The legs hang from it and come after.
        float call = Ease.window(t, CALL, CALL + 0.4F, SNAP + 0.3F, SNAP + 0.6F), play = Ease.window(t, RISE, RISE + 0.6F, TOYS - 0.3F, TOYS + 0.3F), beat = (t - RISE) / 0.55556F, gather = Ease.window(t, CALL - 0.4F, CALL - 0.08F, CALL - 0.02F, CALL + 0.2F);
        // To the tree, to the house, over the shoulder: the hips turn away under the shoulders, and the legs are late.
        float to = aside(t), late = aside(t - 0.18F), lift = Ease.window(t, TOYS - 0.2F, TOYS + 0.4F, CALL - 0.6F, CALL - 0.2F) * Mth.sin(beat * Mth.HALF_PI);
        float bend = 0.07F * lift + 0.1F * sit + 0.03F * Mth.sin(t * 1.7F) + 0.06F * play * Mth.sin(beat * Mth.PI) + 0.2F * gather - 0.2F * call, side = 0.09F * play * Mth.sin(beat * Mth.HALF_PI - 0.3F) + 0.3F * to;
        m.body.xRot = bend;
        m.body.yRot = side;
        m.body.zRot = 0.6F * side;
        float dangle = 0.10F * Mth.sin(t * 1.9F), after = 0.26F * play * Mth.sin(beat * Mth.HALF_PI - 1.1F) + 0.42F * late + 0.12F * lift, y = 12 * Mth.cos(bend), z = 12 * Mth.sin(bend), x = -12 * Mth.sin(0.6F * side);
        m.rightLeg.setPos(-1.9F + x, y, z);
        m.leftLeg.setPos(1.9F + x, y, z);
        m.rightLeg.xRot = Mth.lerp(sit, 0.12F + dangle + 0.35F * call + 0.5F * gather + 0.5F * after, -1.45F);
        m.leftLeg.xRot = Mth.lerp(sit, -0.04F - dangle - 0.15F * call + 0.35F * gather - 0.5F * after, -1.45F);
        m.rightLeg.yRot = Mth.lerp(sit, 0.05F, 0.42F);
        m.leftLeg.yRot = Mth.lerp(sit, -0.05F, -0.42F);
        m.rightLeg.zRot = (0.06F + after) * (1 - sit);
        m.leftLeg.zRot = (-0.06F + after) * (1 - sit);
    }

    // ---- the camera ----

    /** From where the camera looks at him: angle around him (0: his face), distance, height; then where it looks: this far to its right of him, and how high; and the angle of the lens. */
    private float[] shot(float t) {
        if (t < RISE) {
            float k = Ease.glide((t + 0.4F) / (RISE + 0.8F));
            return new float[] {Mth.lerp(k, 158, 116), Mth.lerp(k, 4.3F, 3.2F), Mth.lerp(k, 2.75F, 2.0F), Mth.lerp(k, 0.35F, 0.85F), Mth.lerp(k, 1.7F, 1.86F), 48};
        }
        if (t < TOYS) {
            // From below, and then further and further away, until he is small.
            float k = Ease.smooth((t - RISE + 0.1F) / (TOYS - RISE + 0.3F));
            return new float[] {Mth.lerp(k, 36, -6), Mth.lerp(k, 4.6F, 11), Mth.lerp(k, 0.45F, 0.9F), Mth.lerp(k, 0.25F, 0), Mth.lerp(k, 1.75F, 1.7F), 48};
        }
        if (t < BACK) {
            float k = Ease.glide((t - TOYS + 0.1F) / (BACK - TOYS + 0.2F));
            return new float[] {Mth.lerp(k, 100, 122), Mth.lerp(k, 4.0F, 3.5F), Mth.lerp(k, 1.6F, 1.9F), 0.55F, 2.05F, 46};
        }
        float k = Ease.glide((t - BACK + 0.1F) / (length - BACK)), call = Ease.smooth(t, CALL - 0.7F, CALL + 0.9F);
        return new float[] {Mth.lerp(k, 218, 172), Mth.lerp(k, 3.6F, 4.6F) + 1.9F * call, Mth.lerp(k, 2.0F, 1.7F) - 0.5F * call, 0, 1.72F + 1.0F * Ease.smooth(t, CALL - 0.4F, CALL + 0.6F), 48};
    }

    /** The yaw from him to the camera. */
    private float angle(float t) { return seat + shot(t)[0]; }

    private float distance(float t) { return shot(t)[1]; }

    private Vec3 eye(float t) { float[] s = shot(t); return Rail.around(foot, seat + s[0], s[1], s[2]); }

    @Override protected View camera(float t) {
        float[] s = shot(t);
        var window = Minecraft.getInstance().getWindow();
        // In a narrow window there is no room beside him.
        float room = Ease.span(window.getWidth() / (float) Math.max(1, window.getHeight()), 0.7F, 1.7F), a = angle(t) * Mth.DEG_TO_RAD;
        // The camera looks along -(direction to it), its right is this:
        Vec3 right = new Vec3(Math.cos(a), 0, Math.sin(a));
        return View.at(eye(t), foot.add(right.scale(s[3] * room)).add(0, s[4], 0), 0, s[5]).breathe(t, 0.8F);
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
            boolean right = i >= HOUSE;
            p = swing(p, stand(t, right).add(right ? tree(i - HOUSE, n - HOUSE, t) : house(i, t)), k, b);
            size = Mth.lerp(k, size, right ? 0.42F : i < 25 ? 0.47F : 0.29F);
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
        // The card with his name stays free, and he himself while he rises.
        float card = t < RISE ? Ease.smooth(t, 1.4F, 1.9F) : 0, clear = t < RISE ? 0 : 1 - Ease.smooth(t, RISE + 1.7F, RISE + 2.8F);
        if (card > 0 || clear > 0) {
            View v = camera(t);
            Vec3 ahead = v.look(), right = new Vec3(-ahead.z, 0, ahead.x).normalize(), up = right.cross(ahead);
            float wide = 2 * Mth.sin(v.fov() / 2 * Mth.DEG_TO_RAD) / Mth.cos(v.fov() / 2 * Mth.DEG_TO_RAD);
            float[] at = seen(p, v.pos(), ahead, right, up, wide);
            var window = Minecraft.getInstance().getWindow();
            float aspect = window.getWidth() / (float) Math.max(1, window.getHeight()), half = Math.min(0.42F, 0.21F * aspect);
            float move = free(at[0] - aspect / 2 + Math.min(0.075F * aspect, 0.16F) + half, at[1] + 0.09F, half + 0.22F, 0.17F, card);
            float[] him = seen(feet(t).add(0, 1.15, 0), v.pos(), ahead, right, up, wide);
            move += free(at[0] - him[0], at[1] - him[1], 0.24F, 0.33F, clear * Ease.smooth(him[2] - at[2], -0.5F, 0.2F));
            p = p.add(up.scale(move * wide * at[2]));
            size *= 1 - 0.35F * Ease.clamp(Math.abs(move) * 6);
        }
        return new Toy(p, size * pop * (t < SNAP ? 1 : 0), Ease.span(t, wake, wake + 0.12F));
    }

    /** Where a point is in the picture, from its middle to the right and up, in heights of the picture; and how far away. */
    private static float[] seen(Vec3 p, Vec3 eye, Vec3 ahead, Vec3 right, Vec3 up, float wide) {
        Vec3 d = p.subtract(eye);
        float far = Math.max(0.3F, (float) d.dot(ahead));
        return new float[] {(float) d.dot(right) / far / wide, (float) d.dot(up) / far / wide, far};
    }

    /** How far up or down something at x, y has to go to stay out of a field of this size around 0, 0. It bulges around it, so nothing jumps. */
    private static float free(float x, float y, float wide, float high, float k) {
        float in = high * k * Ease.smooth((1 - Math.abs(x) / wide) * 2.2F);
        return in <= 0 ? 0 : (y < 0 ? -1 : 1) * (Mth.sqrt(y * y + in * in) - Math.abs(y));
    }

    /** Not in a straight line, but with a swing around him. */
    private Vec3 swing(Vec3 a, Vec3 b, float k, float side) {
        float bow = Mth.sin(Ease.clamp(k) * Mth.PI) * (0.5F + 0.7F * side);
        Vec3 d = a.subtract(foot);
        return a.lerp(b, k).add(-d.z * 0.25 * bow, 0.35 * bow, d.x * 0.25 * bow);
    }

    /** Low in front of him and high behind, seen from the camera: so they frame his face and never cover it. */
    private Vec3 ring(float k, boolean inner, float t) {
        float a = k * Mth.TWO_PI + (inner ? 0.62F : -0.40F) * t, r = inner ? 1.6F : 2.5F, x = Mth.cos(a), z = Mth.sin(a), see = angle(t) * Mth.DEG_TO_RAD;
        float front = -x * Mth.sin(see) + z * Mth.cos(see), side = x * Mth.cos(see) + z * Mth.sin(see);
        return foot.add(x * r, 1.5 - front * (inner ? 0.62 : 0.85) + side * (inner ? 0.30 : -0.42) + 0.07 * Mth.sin(a * 3 + t * 2), z * r);
    }

    private Vec3 globe(int i, int n, float t) {
        float v = 1 - 2 * (i + 0.5F) / n, flat = Mth.sqrt(1 - v * v), a = i * 2.39996F + t * 0.55F;
        // It breathes with the bar.
        float r = 3.1F + 0.16F * Mth.sin((t - RISE) / 2.2222F * Mth.TWO_PI);
        return foot.add(Mth.cos(a) * flat * r, 2.4 + v * r * 0.96, Mth.sin(a) * flat * r);
    }

    private static Vec3 spin(double x, double y, double z, float a) { return new Vec3(x * Mth.cos(a) - z * Mth.sin(a), y, x * Mth.sin(a) + z * Mth.cos(a)); }

    /** Where the thing over a hand stands: a little further out than the hand, so his face stays free, and it doesn't follow the hands when they let go of it. */
    private Vec3 stand(float t, boolean right) {
        Vec3 hand = palm(Math.min(t, CALL - 0.45F), right, false);
        return hand.add(hand.subtract(foot).multiply(right ? 0.42 : 0.6, 0, right ? 0.42 : 0.6)).add(0, right ? 0.02 : 0.1, 0);
    }

    private static final float TRUNK = 0.62F, CROWN = 0.42F;

    /** The things hang in the crown of the tree like fruit. */
    private static Vec3 tree(int i, int n, float t) {
        float v = 1 - 1.85F * (i + 0.5F) / n, flat = Mth.sqrt(1 - v * v), a = i * 2.39996F;
        return spin(Mth.cos(a) * flat * CROWN * 1.08, TRUNK + 0.30 + v * CROWN * 0.95, Mth.sin(a) * flat * CROWN * 1.08, t * 0.7F);
    }

    private static final float BRICK = 0.205F;

    /** The door looks more or less at the camera. */
    private float turn(float t) { return (seat + 195) * Mth.DEG_TO_RAD + 0.35F + 0.5F * Mth.sin((t - 10) * 0.75F); }

    /** A little house of 28 blocks: three rounds of walls with a door, two gables and a chimney. The roof is made of petals. */
    private Vec3 house(int i, float t) {
        float x, y, z;
        if (i < 23) {
            // Around the outside; the last place of the lowest round is the door.
            int[] ox = {-1, 0, 1, 1, 1, 0, -1, -1}, oz = {-1, -1, -1, 0, 1, 1, 1, 0};
            int j = i < 7 ? (i + 6) % 8 : (i - 7) % 8;
            x = ox[j]; z = oz[j]; y = i < 7 ? 0 : 1 + (i - 7) / 8;
        } else if (i < 25) {
            x = 0; z = i == 23 ? -0.98F : 0.98F; y = 2.85F;
        } else {
            x = 0.85F; z = -0.75F; y = 3.1F + (i - 25) * 0.62F;
        }
        return spin(x * BRICK, y * BRICK, z * BRICK, turn(t));
    }

    /** Between his raised hands. */
    private Vec3 point(float t) { return palm(t, true).add(palm(t, false)).scale(0.5).add(0, 0.34, 0); }

    /** The light of all toys together, 0 to 1. */
    private static float shine(float t) { return Ease.smooth(t, 0.4F, 2.5F) * (1 - 0.2F * Ease.smooth(t, CALL, SNAP)); }

    @Override protected void draw(WorldDraw w, float t) {
        if (w.solid()) solid(w, t); else light(w, t);
    }

    /** 0 to 1 while something bright falls past his chest: fast, slow in front of him, fast again. */
    private static float falling(float t) { return Ease.span(t, 4.55F, 5.85F); }

    private Vec3 star(float t) {
        float k = 1 - 2 * falling(t);
        return Rail.around(feet(t), facing(t) - 34 - 14 * k, 0.8, 1.32 + 2.8 * k * k * k + 0.12 * k);
    }

    /** The edge of light around him, the lights near him, and the glimpses. */
    private void light(float t) {
        float shine = shine(t), out = 1 - Ease.smooth(t, SNAP, SNAP + 0.1F), a = angle(t) * Mth.DEG_TO_RAD, beat = (t - RISE) / 0.55556F * Mth.PI;
        float toys = Ease.smooth(t, TOYS, TOYS + 0.6F) * (1 - Ease.smooth(t, CALL, CALL + 0.4F)), gather = Ease.smooth(t, CALL + 0.1F, SNAP - 0.05F);
        Vec3 back = new Vec3(Math.sin(a), 0, -Math.cos(a)), side = new Vec3(Math.cos(a), 0, Math.sin(a)), mid = feet(t).add(0, 1.1, 0);
        lit.lamps.clear();
        lit.edge = (0.12F + 0.68F * shine + 0.3F * gather) * out;
        lit.from = gather > 0 ? new Vec3(0, 1, 0) : side.scale(t < RISE ? -0.75 : t < TOYS ? 0.3 : 0.7).add(0, 0.7, 0);
        lit.dim = 0.03F * out;
        lit.lamps.add(new Lit.Lamp(mid.add(back.scale(1.5)).add(side.scale(-1.5)).add(0, 1.2, 0), 0xFFB45A, 1.5F * shine * out, 4.5F));
        lit.lamps.add(new Lit.Lamp(mid.add(back.scale(1.5)).add(side.scale(1.5)).add(0, 0.8, 0), 0xFF9FB4, 0.9F * shine * out, 4.5F));
        // The gold of the crown while the camera comes closer; the tie and the collar when the star falls; the hand; the beard; the crown once more.
        lit.glint = Ease.span(t, 2.75F, 3.65F);
        if (lit.glint >= 1 || lit.glint <= 0) lit.glint = -1;
        lit.crown = 0.16F * Ease.window(t, 2.6F, 3, 3.5F, 3.9F) + 0.55F * Ease.window(t, TIP + 0.3F, TIP + 0.5F, TIP + 0.8F, TIP + 1.05F);
        float fall = falling(t), near = fall > 0 && fall < 1 ? (float) Math.exp(-Math.pow((star(t).y - feet(t).y - 1.3) / 0.45, 2)) : 0;
        lit.chest = near;
        if (fall > 0 && fall < 1) lit.lamps.add(new Lit.Lamp(star(t), 0xFFE2A8, 1.3F, 1.7F));
        float conduct = Ease.window(t, RISE, RISE + 0.6F, TOYS - 0.4F, TOYS), carry = 0.85F * toys;
        lit.right = (conduct * (0.55F + 0.35F * Mth.sin(beat / 2)) + carry + 0.4F * tip(t) + gather) * out;
        lit.left = (conduct * (0.55F - 0.35F * Mth.sin(beat / 2)) + carry + gather) * out;
        lit.beard = 0.62F * Ease.window(t, 11.75F, 12.0F, 12.3F, 12.6F);
        if (toys > 0) {
            lit.lamps.add(new Lit.Lamp(stand(t, true).add(0, TRUNK + 0.2, 0), 0xA8F07C, 0.9F * toys, 2.3F));
            lit.lamps.add(new Lit.Lamp(stand(t, false).add(0, 0.3, 0), 0xFFB860, 1.1F * toys, 2.3F));
        }
        if (gather > 0) lit.lamps.add(new Lit.Lamp(point(t), 0xFFD9A0, 2.2F * gather * out, 3));
    }

    private void solid(WorldDraw w, float t) {
        if (hero == null || lit == null) return;
        PoseStack pose = w.pose();
        // A soft body: it stretches when he shoots up and gives when he lands.
        float stretch = 1 + 0.07F * Ease.window(t, RISE, RISE + 0.12F, RISE + 0.12F, RISE + 0.5F) - 0.06F * Ease.window(t, RISE - 0.35F, RISE - 0.05F, RISE - 0.05F, RISE + 0.1F)
                + 0.09F * Ease.window(t, CALL, CALL + 0.15F, CALL + 0.15F, CALL + 0.6F) - 0.07F * Ease.window(t, CALL - 0.4F, CALL - 0.06F, CALL - 0.06F, CALL + 0.08F);
        light(t);
        lit.draw(w, hero, stretch);
        var items = Minecraft.getInstance().getItemRenderer();
        float grown = Ease.pop(Ease.span(t, TOYS - 0.1F, TOYS + 0.7F)) * (1 - Ease.smooth(t, CALL, CALL + 0.45F));
        for (int i = 0; i < 5 && grown > 0.02F; i++) {
            Vec3 log = stand(t, true).add(0, (i + 0.5) * 0.125 * grown, 0);
            pose.pushPose();
            pose.translate(log.x - w.cam().x, log.y - w.cam().y, log.z - w.cam().z);
            pose.mulPose(Axis.YP.rotation(-t * 0.7F));
            pose.scale(0.5F * grown, 0.5F * grown, 0.5F * grown);
            pose.translate(0, -0.1875, 0);
            items.renderStatic(LOG, ItemDisplayContext.GROUND, 15728880, OverlayTexture.NO_OVERLAY, pose, w.buffers(), w.level(), 0);
            pose.popPose();
        }
        float fall = falling(t);
        if (fall > 0 && fall < 1) {
            Vec3 star = star(t);
            pose.pushPose();
            pose.translate(star.x - w.cam().x, star.y - w.cam().y, star.z - w.cam().z);
            pose.mulPose(Axis.YP.rotation(t * 3));
            pose.scale(0.8F, 0.8F, 0.8F);
            pose.translate(0, -0.125, 0);
            items.renderStatic(STAR, ItemDisplayContext.GROUND, 15728880, OverlayTexture.NO_OVERLAY, pose, w.buffers(), w.level(), 0);
            pose.popPose();
        }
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
            // Each turns by itself, but in the house every block has to lie straight.
            float still = i < HOUSE ? Ease.smooth(t, TOYS - 0.3F, TOYS + 0.8F) * (1 - Ease.smooth(t, CALL, CALL + 0.4F)) : 0, own = t * (0.9F + 0.6F * Ease.noise(i, 44)) + i;
            p.mulPose(Axis.YP.rotation(Mth.lerp(still, own, Mth.HALF_PI * Math.round((own + turn(t)) / Mth.HALF_PI) - turn(t))));
            p.mulPose(Axis.XP.rotation(0.22F * (1 - still) * Mth.sin(t * 1.4F + i)));
            // Close to the lens they shrink away instead of filling the picture.
            float lens = Mth.lerp(Ease.smooth(t, TOYS - 0.2F, TOYS), 1.2F, 0.5F), size = toy.size * fit[i] * Ease.smooth((float) toy.at.distanceTo(w.cam()), lens, lens * 2.5F);
            p.scale(size, size, size);
            p.translate(-centre[i].x, -centre[i].y, -centre[i].z);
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
        pool.draw(w, 0xFFD9A0, 2.0F * shine * out);
        Vec3 away = mid.subtract(w.cam()).normalize();
        // Bigger when he is far away, so that he always stands dark in front of it.
        float big = 1 + 0.12F * Math.max(0, distance(t) - 4);
        // Behind him, so that a black suit stands out against it.
        Fx.glow(w, mid.add(away.scale(1.6)), 3.4F * big, 0xF0902C, 0.46F * shine * out);
        Fx.glow(w, mid.add(away.scale(1.2)), 1.7F * big, 0xFFD890, (0.36F + 0.06F * beat) * shine * out);
        // A spark on the crown where the gleam is, and the light of what falls past him.
        if (lit != null && lit.glint > 0) {
            Vec3 p = lit.gleam(w, lit.glint);
            float k = Mth.sin(lit.glint * Mth.PI);
            if (p != null) { Fx.glow(w, p, 0.5F * k, 0xFFD070, 0.7F * k); Fx.glow(w, p, 0.16F * k, 0xFFFFFF, k); }
        }
        float fall = falling(t);
        if (fall > 0 && fall < 1) for (int i = 0; i < 9; i++) Fx.glow(w, star(t - i * 0.035F), (i == 0 ? 0.42F : 0.2F) * (1 - i * 0.08F), i == 0 ? 0xFFE9C0 : 0xFFC05A, (0.6F - 0.06F * i) * Math.min(1, 6 * Math.min(fall, 1 - fall)));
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
                // Not across a cut.
                if (t >= RISE && t - tail * 0.035F < RISE) break;
                Vec3 was = toy(i, t - tail * 0.035F).at;
                float far = (float) was.distanceTo(toy.at);
                if (far > 0.07F * tail) Fx.glow(w, was, 0.17F * (1 - tail * 0.2F), 0xFFB347, Math.min(0.4F, far * 0.9F) * (1 - tail * 0.22F) * out);
            }
        }
        // The crown of the tree, and somebody is at home in the house.
        float grown = Ease.pop(Ease.span(t, TOYS + 0.1F, TOYS + 0.9F)) * (1 - Ease.smooth(t, CALL, CALL + 0.4F));
        if (grown > 0.02F) {
            Fx.leaves(w, stand(t, true).add(0, TRUNK * Math.min(1, grown) + 0.30, 0), CROWN * grown, 130, t);
            Fx.glow(w, stand(t, true).add(0, TRUNK + 0.3, 0), 1.1F, 0x6FD85A, 0.28F * grown);
            Fx.roof(w, stand(t, false).add(0, BRICK * 2.45F, 0), turn(t), BRICK * 1.95F * grown, BRICK * 2.0F * grown, BRICK * 1.75F * grown, 0xB5312B);
            Fx.glow(w, stand(t, false).add(0, BRICK * 0.8F, 0), 0.5F, 0xFFC060, 0.9F * grown);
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
            Fx.glow(w, p, 0.35F + 0.5F * gather + 1.5F * burst, 0xFFE2A8, gather);
            Fx.glow(w, p, 0.16F + 0.22F * gather, 0xFFFFFF, gather);
            Fx.glow(w, p, 2.4F * gather, 0xF2A03A, 0.35F * gather);
        }
    }

    // ---- the picture ----

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.card(g, Component.translatable("skm4intro.compiler.name"), Component.translatable("skm4intro.compiler.role"), t, 1.75F, RISE - 0.02F, true, width, height);
        int count = Math.max(1, Math.round(mods * Ease.out(Ease.span(t, 5.0F, 6.7F))));
        Titles.word(g, Component.translatable("skm4intro.compiler.1", String.valueOf(count)), t, 5.0F, 8.7F, width, height);
        Titles.speech(g, Component.translatable("skm4intro.compiler.name"), Component.translatable("skm4intro.compiler.2"), t, 9.62F, 14.45F, width, height);
    }

    /** Midnight: the moon stands high, the stars move just enough to notice. */
    @Override protected float sun(float t) { return 17100 + t * 22; }

    @Override protected Look.Grade grade(float t) {
        float shine = shine(t), snap = Ease.window(t, SNAP - 0.1F, SNAP, SNAP, SNAP + 0.1F);
        // Close to him the land behind turns soft; wide pictures stay sharp for the stars.
        float close = t < RISE ? Ease.smooth(t, 1.2F, 2.8F) : t < TOYS ? 0 : 1 - Ease.smooth(t, CALL - 0.4F, CALL + 0.5F);
        float dark = Math.max(1 - Ease.smooth(t, 0, 0.9F), Ease.smooth(t, SNAP + 0.03F, SNAP + 0.17F));
        return new Look.Grade(Mth.lerp(shine, -0.3F, 0.22F), 1 + 0.35F * snap, 0.75F + 0.6F * snap, 0.8F, 0, 0, 0, 0).focus(distance(t) + 0.6F, 0.75F * close).fade(dark, 0x000000);
    }
}
