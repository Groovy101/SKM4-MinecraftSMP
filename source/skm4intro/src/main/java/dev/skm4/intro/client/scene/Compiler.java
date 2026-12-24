package dev.skm4.intro.client.scene;

import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.skm4.intro.client.Actor;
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

/** Night. Somebody hovers in the dark and works; the mods light up around him one by one, and he plays them like an orchestra. */
public final class Compiler extends Scene {
    private static final int MOST = 56, HOUSE = 28;
    /** Bar lines: the light reaches his face, he stands up, tree and house, both hands up. */
    private static final float FACE = 2.22F, RISE = 4.44F, TOYS = 8.89F, CALL = 14.8F, SNAP = 15.62F;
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
    private int mods;
    private static final ItemStack LOG = new ItemStack(Items.OAK_LOG);
    private Actor hero;

    public Compiler(float from, float to) {
        super("compiler", from, to);
        // Typing in the dark, and things waking up.
        for (int i = 0; i < 14; i++) { int n = i; cue(0.35F + i * 0.13F + 0.05F * Ease.noise(i, 70), () -> Score.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F + 0.3F * Ease.noise(n, 71), 0.07F)); }
        cue(FACE, () -> Score.sound(SoundEvents.BEACON_ACTIVATE, 1.3F, 0.5F));
        cue(RISE, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 0.8F));
        cue(TOYS, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.8F));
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
        for (int i = 0; i < block.length; i++) block[i] = solid(toys.get(i));
    }

    /** How high he has to be here, so that nothing stands between him and the camera all the way around. */
    private float height(Stage.Spot s, float yaw) {
        foot = new Vec3(s.at().x, 0, s.at().z);
        seat = yaw;
        float y = set.stage.ground(foot.x, foot.z);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) y = Math.max(y, set.stage.top(foot.x + x, foot.z + z) - 0.1F);
        Vec3 chest = foot.add(0, 1.3, 0);
        for (int i = 0; i <= 16; i++) {
            Vec3 eye = eye(length * i / 16);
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
        for (int i = 0; i <= 3; i++) for (int far = 9; far <= 27; far += 6) {
            Vec3 p = Rail.around(foot, yaw(length * i / 3) + 180, far, 0);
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
        a = to(a, new float[]{-1.18F - weigh - 0.25F * shrug, 0.95F + 0.2F * shrug, 0.15F, -1.18F + weigh - 0.25F * shrug, -0.95F - 0.2F * shrug, -0.15F}, Ease.pop(Ease.span(t, TOYS - 0.1F, TOYS + 0.6F)));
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
        float d = Mth.lerp(Ease.smooth(t, -0.6F, 3.3F), 7.6F, 4.0F);
        d = Mth.lerp(Ease.smooth(t, 3.9F, 6.6F), d, 7.4F);
        d = Mth.lerp(Ease.smooth(t, 8.0F, 10.6F), d, 5.0F);
        return d - 0.05F * Math.max(0, t - 9) + 1.5F * Ease.smooth(t, CALL - 0.7F, CALL + 0.9F);
    }

    private Vec3 eye(float t) {
        float high = Mth.lerp(Ease.smooth(t, 0, 3), 2.7F, 1.95F);
        high = Mth.lerp(Ease.smooth(t, 3.9F, 6.6F), high, 1.2F);
        high = Mth.lerp(Ease.smooth(t, 8, 10.6F), high, 1.9F) - 0.7F * Ease.smooth(t, CALL - 0.6F, CALL + 0.7F);
        return Rail.around(foot, yaw(t), distance(t), high);
    }

    @Override protected View camera(float t) {
        Vec3 eye = eye(t);
        // At his face for the name card (he stands left of the middle then), at the middle of everything while it plays.
        float high = Mth.lerp(Ease.smooth(t, 0, 3), 1.75F, 1.95F);
        // Higher in the picture while the line about the mods stands below him.
        high = Mth.lerp(Ease.smooth(t, 3.9F, 5.6F), high, 1.6F);
        high = Mth.lerp(Ease.smooth(t, 8, 10.6F), high, 1.95F) + 0.95F * Ease.smooth(t, CALL - 0.4F, CALL + 0.6F);
        var window = Minecraft.getInstance().getWindow();
        // In a narrow window there is no room beside him.
        float room = Ease.span(window.getWidth() / (float) Math.max(1, window.getHeight()), 0.7F, 1.7F), aside = 0.95F * room * Ease.window(t, 0.4F, 2.6F, 4.0F, 6.0F), a = yaw(t) * Mth.DEG_TO_RAD;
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
        // His face stays free, and so does the card with his name.
        float face = Ease.smooth(t, 0.8F, 1.8F) * (1 - Ease.smooth(t, TOYS - 0.3F, TOYS + 0.6F)), card = Ease.window(t, FACE - 0.5F, FACE + 0.1F, 4.6F, 5.2F);
        if (face > 0) {
            View v = camera(t);
            Vec3 ahead = v.look(), right = new Vec3(-ahead.z, 0, ahead.x).normalize(), up = right.cross(ahead);
            float wide = 2 * Mth.sin(v.fov() / 2 * Mth.DEG_TO_RAD) / Mth.cos(v.fov() / 2 * Mth.DEG_TO_RAD);
            float[] head = seen(feet(t).add(0, 1.62, 0), v.pos(), ahead, right, up, wide), at = seen(p, v.pos(), ahead, right, up, wide);
            var window = Minecraft.getInstance().getWindow();
            float aspect = window.getWidth() / (float) Math.max(1, window.getHeight()), half = Math.min(0.42F, 0.21F * aspect);
            float move = free(at[0] - head[0], at[1] - head[1], 0.30F, 0.135F, face * Ease.smooth(head[2] - at[2], -0.4F, 0.3F));
            move += free(at[0] - aspect / 2 + Math.min(0.075F * aspect, 0.16F) + half, at[1] + move + 0.09F, half + 0.22F, 0.17F, card);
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
        float a = k * Mth.TWO_PI + (inner ? 0.62F : -0.40F) * t, r = inner ? 1.6F : 2.5F, x = Mth.cos(a), z = Mth.sin(a), see = yaw(t) * Mth.DEG_TO_RAD;
        float front = -x * Mth.sin(see) + z * Mth.cos(see), side = x * Mth.cos(see) + z * Mth.sin(see);
        return foot.add(x * r, 1.5 - front * (inner ? 0.62 : 0.85) + side * (inner ? 0.30 : -0.42) + 0.07 * Mth.sin(a * 3 + t * 2), z * r);
    }

    private Vec3 globe(int i, int n, float t) {
        float v = 1 - 2 * (i + 0.5F) / n, flat = Mth.sqrt(1 - v * v), a = i * 2.39996F + t * 0.55F;
        // It breathes with the bar.
        float r = 2.35F + 0.14F * Mth.sin((t - RISE) / 2.2222F * Mth.TWO_PI);
        return foot.add(Mth.cos(a) * flat * r, 1.75 + v * r * 0.96, Mth.sin(a) * flat * r);
    }

    private static Vec3 spin(double x, double y, double z, float a) { return new Vec3(x * Mth.cos(a) - z * Mth.sin(a), y, x * Mth.sin(a) + z * Mth.cos(a)); }

    /** Where the thing over a hand stands: a little further out than the hand, so his face stays free, and it doesn't follow the hands when they let go of it. */
    private Vec3 stand(float t, boolean right) {
        Vec3 hand = palm(Math.min(t, CALL - 0.45F), right);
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
    private float turn(float t) { return yaw(t) * Mth.DEG_TO_RAD + 0.35F + 0.5F * Mth.sin((t - 10) * 0.75F); }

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
    private static float shine(float t) { return Ease.smooth(t, 0.4F, 2.5F) * (1 - 0.35F * Ease.smooth(t, CALL, SNAP)); }

    @Override protected void draw(WorldDraw w, float t) {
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
            float size = toy.size * (block[i] ? 1.75F : 1.05F) * Ease.smooth((float) toy.at.distanceTo(w.cam()), 1.2F, 3.0F);
            p.scale(size, size, size);
            // The game shows things on the ground a little above their place.
            p.translate(0, block[i] ? -0.1875 : -0.125, 0);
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
        return new Look.Grade(Mth.lerp(shine, -0.3F, 0.22F), 1 + 0.35F * snap, 0.75F + 0.6F * snap, 0.8F, 0, 0, 0, 0).focus(distance(t) + 0.6F, 0.75F * close).fade(dark, 0x000000);
    }
}
