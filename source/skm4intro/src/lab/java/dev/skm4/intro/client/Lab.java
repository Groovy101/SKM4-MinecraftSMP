package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import javax.imageio.ImageIO;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.LayerDefinitions;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Plays the film without the game, a graphics card or a world: the real scenes, cameras, moves and joints, drawn by a small software renderer over a flat meadow.
 * Only for looking at movements; light, water, weather, machines and most effects are missing. See tools/lab.sh.
 *   Lab frames FROM TO FPS WIDTH HEIGHT FOLDER   one picture for each moment
 *   Lab track FROM TO FPS FILE                   where hands and feet are, for lab checks
 *   Lab moves FOLDER [NAME]                      every move of the library, one row of pictures each, from the side and half from the front
 */
public final class Lab {
    static final sun.misc.Unsafe U;
    static {
        try { Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true); U = (sun.misc.Unsafe) f.get(null); } catch (ReflectiveOperationException e) { throw new Error(e); }
    }

    @SuppressWarnings("unchecked") static <T> T make(Class<T> c) { try { return (T) U.allocateInstance(c); } catch (InstantiationException e) { throw new Error(e); } }

    static Field field(Class<?> c, String name) {
        for (Class<?> k = c; k != null; k = k.getSuperclass()) try { return k.getDeclaredField(name); } catch (NoSuchFieldException ignored) { }
        throw new Error(c + " has no " + name);
    }
    @SuppressWarnings("deprecation") static void set(Object o, Class<?> c, String name, Object v) {
        Field f = field(c, name);
        if (o == null) U.putObject(U.staticFieldBase(f), U.staticFieldOffset(f), v); else U.putObject(o, U.objectFieldOffset(f), v);
    }
    static void set(Object o, String name, Object v) { set(o, o.getClass(), name, v); }
    @SuppressWarnings("deprecation") static void flag(Object o, Class<?> c, String name, boolean v) {
        Field f = field(c, name);
        if (o == null) U.putBoolean(U.staticFieldBase(f), U.staticFieldOffset(f), v); else U.putBoolean(o, U.objectFieldOffset(f), v);
    }

    @SuppressWarnings("deprecation") static void number(Object o, String name, int v) { U.putInt(o, U.objectFieldOffset(field(o.getClass(), name)), v); }

    // ---- pictures ----

    static final Map<String, BufferedImage> PICTURES = new HashMap<>();
    static BufferedImage picture(ResourceLocation at) {
        return PICTURES.computeIfAbsent(at.toString(), k -> {
            try (var in = Lab.open(at)) { return in == null ? null : ImageIO.read(in); } catch (java.io.IOException e) { return null; }
        });
    }
    static final List<java.util.zip.ZipFile> JARS = new ArrayList<>();
    static java.io.InputStream open(ResourceLocation at) throws java.io.IOException {
        String p = "assets/" + at.getNamespace() + "/" + at.getPath();
        var in = Lab.class.getClassLoader().getResourceAsStream(p);
        if (in != null) return in;
        for (var z : JARS) { var e = z.getEntry(p); if (e != null) return z.getInputStream(e); }
        return null;
    }

    static final class Files2 implements ResourceManager {
        public java.util.Set<String> getNamespaces() { return java.util.Set.of(); }
        public Optional<Resource> getResource(ResourceLocation at) {
            try (var in = Lab.open(at)) { if (in == null) return Optional.empty(); byte[] all = in.readAllBytes(); return Optional.of(new Resource(null, () -> new java.io.ByteArrayInputStream(all))); } catch (java.io.IOException e) { return Optional.empty(); }
        }
        public List<Resource> getResourceStack(ResourceLocation at) { return getResource(at).stream().toList(); }
        public Map<ResourceLocation, Resource> listResources(String a, java.util.function.Predicate<ResourceLocation> b) { return Map.of(); }
        public Map<ResourceLocation, List<Resource>> listResourceStacks(String a, java.util.function.Predicate<ResourceLocation> b) { return Map.of(); }
        public java.util.stream.Stream<PackResources> listPacks() { return java.util.stream.Stream.of(); }
    }

    // ---- drawing ----

    /** Collects faces of four corners, relative to the camera. */
    static final class Pen implements VertexConsumer {
        final BufferedImage t; final int tint; final boolean draw;
        final Vector3f[] p = new Vector3f[4]; final float[] uv = new float[8]; int n = 0;
        int color = -1;
        List<Vector3f> keep;
        Pen(BufferedImage t, int tint, boolean draw) { this.t = t; this.tint = tint; this.draw = draw; }
        public VertexConsumer addVertex(float x, float y, float z) { if (n == 4) flush(); p[n++] = new Vector3f(x, y, z); if (keep != null) keep.add(p[n - 1]); return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { color = a << 24 | r << 16 | g << 8 | b; return this; }
        public VertexConsumer setUv(float u, float v) { uv[(n - 1) * 2] = u; uv[(n - 1) * 2 + 1] = v; return this; }
        public VertexConsumer setUv1(int u, int v) { return this; }
        public VertexConsumer setUv2(int u, int v) { return this; }
        public VertexConsumer setNormal(float x, float y, float z) { return this; }
        void flush() {
            if (n == 4 && draw) {
                float[] m = Raster.normal(p[0], p[1], p[2]);
                if (m[0] * p[0].x + m[1] * p[0].y + m[2] * p[0].z > 0) { m[0] = -m[0]; m[1] = -m[1]; m[2] = -m[2]; }
                float l = 0.74F + 0.2F * m[1] + 0.12F * m[0] + 0.06F * m[2];
                Raster.face(p[0], p[1], p[2], p[3], Raster.shade(t == null ? tint : 0xFFFFFF, l), t, t == null ? null : uv);
            }
            n = 0;
        }
    }

    /** Solid things of the scenes themselves; light, dust and haze are left out. */
    static final class Pens extends MultiBufferSource.BufferSource {
        final List<Pen> all = new ArrayList<>();
        boolean solid;
        Pens() { super(null, new LinkedHashMap<>()); }
        @Override public VertexConsumer getBuffer(RenderType t) {
            String n = t.toString();
            boolean entity = n.contains("entity_") && !n.contains("translucent") || n.contains("cutout");
            BufferedImage pic = null;
            var m = java.util.regex.Pattern.compile("([a-z0-9_.-]+:textures/[a-z0-9_./-]+png)").matcher(n);
            if (m.find()) pic = picture(ResourceLocation.parse(m.group(1)));
            Pen p = new Pen(pic, 0xB0A090, solid && entity);
            all.add(p);
            return p;
        }
        @Override public void endBatch() { for (Pen p : all) p.flush(); all.clear(); }
        @Override public void endLastBatch() { endBatch(); }
        @Override public void endBatch(RenderType t) { endBatch(); }
    }

    static final class Blocks2 extends BlockRenderDispatcher {
        static final Models MODELS = make(Models.class);
        private Blocks2() { super(null, null, null); }
        @Override public ModelBlockRenderer getModelRenderer() { return MODELS; }
        @Override public BakedModel getBlockModel(BlockState s) { return null; }
        @Override public void renderSingleBlock(BlockState s, PoseStack p, MultiBufferSource b, int light, int over, net.neoforged.neoforge.client.model.data.ModelData d, RenderType t) { block(p.last(), s, -1); }
        @Override public void renderSingleBlock(BlockState s, PoseStack p, MultiBufferSource b, int light, int over) { block(p.last(), s, -1); }
    }
    static final class Models extends ModelBlockRenderer {
        private Models() { super(null); }
        @Override public void renderModel(PoseStack.Pose p, VertexConsumer c, BlockState s, BakedModel m, float r, float g, float b, int light, int over) { block(p, s, (int) (r * 255) << 16 | (int) (g * 255) << 8 | (int) (b * 255)); }
    }
    static void block(PoseStack.Pose p, BlockState s, int tint) {
        Shape q = Shape.of(s);
        int c = tint == -1 || tint == 0xFFFFFF ? q.rgb : (q.rgb >> 16 & 255) * (tint >> 16 & 255) / 255 << 16 | (q.rgb >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (q.rgb & 255) * (tint & 255) / 255;
        Raster.box(p.pose(), Raster.cam, 0, 0, 0, q.box, c, 0, 0);
    }
    static final class Items2 extends ItemRenderer {
        private Items2() { super(null, null, null, null, null); }
        @Override public net.minecraft.client.renderer.ItemModelShaper getItemModelShaper() { return make(Shaper.class); }
        @Override public BakedModel getModel(ItemStack s, Level l, LivingEntity e, int seed) { return new Plain(s.getItem() instanceof BlockItem); }
        @Override public void renderStatic(ItemStack s, ItemDisplayContext c, int light, int over, PoseStack p, MultiBufferSource b, Level l, int seed) { item(s, p); }
        @Override public void renderStatic(LivingEntity e, ItemStack s, ItemDisplayContext c, boolean left, PoseStack p, MultiBufferSource b, Level l, int light, int over, int seed) { item(s, p); }
    }
    /** Only says whether it is a block. */
    record Plain(boolean isGui3d) implements BakedModel {
        public List<net.minecraft.client.renderer.block.model.BakedQuad> getQuads(BlockState s, net.minecraft.core.Direction d, net.minecraft.util.RandomSource r) { return List.of(); }
        public boolean useAmbientOcclusion() { return false; }
        public boolean usesBlockLight() { return false; }
        public boolean isCustomRenderer() { return false; }
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() { return null; }
        public net.minecraft.client.renderer.block.model.ItemOverrides getOverrides() { return net.minecraft.client.renderer.block.model.ItemOverrides.EMPTY; }
    }
    static final class Shaper extends net.minecraft.client.renderer.ItemModelShaper {
        private Shaper() { super(null); }
        @Override public BakedModel getItemModel(ItemStack s) { return new Plain(s.getItem() instanceof BlockItem); }
    }
    /** A card, or a cube for blocks, one block large around the origin. */
    static void item(ItemStack s, PoseStack p) {
        if (s.isEmpty()) return;
        var id = BuiltInRegistries.ITEM.getKey(s.getItem());
        BufferedImage t = picture(id.withPath(k -> "textures/item/" + k + ".png"));
        p.pushPose();
        p.translate(-0.5F, -0.5F, -0.5F);
        if (t == null && s.getItem() instanceof BlockItem b) block(p.last(), b.getBlock().defaultBlockState(), -1);
        else if (t == null && s.is(net.minecraft.world.item.Items.SHIELD)) {
            Raster.box(p.last().pose(), Raster.cam, 0, 0, 0, new float[] {0.12F, -0.2F, 0.45F, 0.88F, 1.2F, 0.52F}, 0x9A7040, 0, 0);
        } else {
            for (float z : new float[] {0.47F, 0.53F}) {
                Vector3f[] c = {new Vector3f(0, 0, z), new Vector3f(1, 0, z), new Vector3f(1, 1, z), new Vector3f(0, 1, z)};
                for (Vector3f v : c) p.last().pose().transformPosition(v);
                Raster.face(c[0], c[1], c[2], c[3], 0xFFFFFF, t, new float[] {0, 0.999F, 0.999F, 0.999F, 0.999F, 0, 0, 0});
            }
        }
        p.popPose();
    }

    // ---- people ----

    static final class Body extends PlayerModel<Actor> {
        Actor now;
        Body(boolean slim) { super(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot(), slim); }
        @Override public void translateToHand(HumanoidArm arm, PoseStack p) { super.translateToHand(arm, p); if (now != null) now.hand(arm, p); }
    }
    static Body wide, slim;
    static ElytraModel<Actor> wings;
    static final Map<EntityType<?>, EntityModel<?>> ANIMALS = new HashMap<>();
    static final Map<EntityType<?>, String> COATS = new HashMap<>();

    record Seen(Actor who, Vector3f[] feet, Vector3f[] all) {}
    static List<Seen> seen = new ArrayList<>();
    private static java.lang.reflect.Method before, hand;

    static void warp(Entity e, PoseStack p) {
        Warp w = Warp.of(e);
        float yaw = ((LivingEntity) e).yBodyRot;
        p.mulPose(Axis.YP.rotationDegrees(-yaw));
        p.translate(0, w.middle, 0);
        p.mulPose(Axis.YP.rotationDegrees(-w.spin));
        p.mulPose(Axis.ZP.rotationDegrees(w.roll));
        p.mulPose(Axis.XP.rotationDegrees(w.pitch));
        p.translate(0, -w.middle, 0);
        p.scale(w.wide, w.tall, w.wide);
        p.mulPose(Axis.YP.rotationDegrees(yaw));
    }

    static boolean gone(Entity e) { return e.getY() < e.level().getMinBuildHeight(); }

    static void actor(Actor a, Pens pens) {
        Body m = a.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? slim : wide;
        PoseStack p = new PoseStack();
        p.translate(a.getX() - Raster.cam.x, a.getY() - Raster.cam.y, a.getZ() - Raster.cam.z);
        if (a.isCrouching()) p.translate(0, -0.125, 0);
        warp(a, p);
        p.pushPose();
        // As the game's own renderer does it.
        p.mulPose(Axis.YP.rotationDegrees(180 - a.yBodyRot));
        float pitch = a.getXRot(), swim = a.getSwimAmount(1);
        if (a.isFallFlying()) {
            float f = a.getFallFlyingTicks() + 1, k = Mth.clamp(f * f / 100, 0, 1);
            p.mulPose(Axis.XP.rotationDegrees(k * (-90 - pitch)));
            Vec3 v = a.getViewVector(1), d = a.getDeltaMovement();
            double d0 = d.horizontalDistanceSqr(), d1 = v.horizontalDistanceSqr();
            if (d0 > 0 && d1 > 0) p.mulPose(Axis.YP.rotation((float) (Math.signum(d.x * v.z - d.z * v.x) * Math.acos(Math.min(1, (d.x * v.x + d.z * v.z) / Math.sqrt(d0 * d1))))));
        } else if (swim > 0) {
            p.mulPose(Axis.XP.rotationDegrees(Mth.lerp(swim, 0, -90)));
            if (a.isVisuallySwimming()) p.translate(0, -1, 0.3F);
        }
        p.scale(-1, -1, 1);
        p.scale(0.9375F, 0.9375F, 0.9375F);
        p.translate(0, -1.501F, 0);
        Actor.straighten(m);
        m.now = null;
        m.attackTime = a.getAttackAnim(1);
        m.riding = a.isPassenger();
        m.young = false;
        m.crouching = a.isCrouching();
        m.rightArmPose = pose(a, InteractionHand.MAIN_HAND);
        m.leftArmPose = pose(a, InteractionHand.OFF_HAND);
        if (m.rightArmPose.isTwoHanded()) m.leftArmPose = a.getOffhandItem().isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        float pos = a.walkAnimation.position(1), speed = Math.min(1, a.walkAnimation.speed(1));
        m.prepareMobModel(a, pos, speed, 1);
        m.setupAnim(a, pos, speed, 1, Mth.wrapDegrees(a.yHeadRot - a.yBodyRot), pitch);
        if (a.act(m)) m.now = a;
        Pen pen = new Pen(picture(a.getSkin().texture()), 0xFFFFFF, true);
        pen.keep = new ArrayList<>();
        m.renderToBuffer(p, pen, 0, 0, -1);
        pen.flush();
        // Soles: the corners of the lower ends of both legs.
        Vector3f[] feet = new Vector3f[8];
        int n = 0;
        for (ModelPart l : new ModelPart[] {m.rightLeg, m.leftLeg}) {
            p.pushPose();
            l.translateAndRotate(p);
            for (int i = 0; i < 4; i++) feet[n++] = world(p.last().pose().transformPosition(new Vector3f((i & 1) == 0 ? -2 : 2, 12, (i & 2) == 0 ? -2 : 2).div(16)));
            p.popPose();
        }
        Vector3f[] all = new Vector3f[pen.keep.size()];
        for (int i = 0; i < all.length; i++) all[i] = world(new Vector3f(pen.keep.get(i)));
        seen.add(new Seen(a, feet, all));
        // Hands.
        held(a, m, p, HumanoidArm.RIGHT, a.getMainHandItem());
        held(a, m, p, HumanoidArm.LEFT, a.getOffhandItem());
        if (a.getItemBySlot(EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.ELYTRA)) {
            p.pushPose();
            p.translate(0, 0, 0.125F);
            wings.setupAnim(a, pos, speed, 1, 0, 0);
            Pen e = new Pen(picture(ResourceLocation.withDefaultNamespace("textures/entity/elytra.png")), 0xC0C0D0, true);
            wings.renderToBuffer(p, e, 0, 0, -1);
            e.flush();
            p.popPose();
        }
        p.popPose();
        // Props, and where the hands are: the film's own code.
        try {
            hand.invoke(null, a.warp.right, HumanoidArm.RIGHT, m, a, p, pens, 0);
            hand.invoke(null, a.warp.left, HumanoidArm.LEFT, m, a, p, pens, 0);
            if (a.warp.back != null) {
                p.pushPose();
                p.mulPose(Axis.YP.rotationDegrees(180 - a.yBodyRot));
                p.scale(-0.9375F, -0.9375F, 0.9375F);
                p.translate(0, -1.501F, 0);
                m.body.translateAndRotate(p);
                a.warp.back.draw(p, pens, 0);
                p.popPose();
            }
            for (HumanoidArm arm : HumanoidArm.values()) set(a.warp, arm == HumanoidArm.RIGHT ? "rightHand" : "leftHand", fist.invoke(null, arm, m, a, p));
            blade.invoke(a.warp, m, a, p);
        } catch (ReflectiveOperationException e) { complain("hands", e); }
        pens.endBatch();
    }
    private static java.lang.reflect.Method fist, blade;

    static Vector3f world(Vector3f v) { return v.add((float) (Raster.cam.x - BASE.x), (float) (Raster.cam.y - BASE.y), (float) (Raster.cam.z - BASE.z)); }
    /** Numbers in the track are counted from here. */
    static final Vec3 BASE = new Vec3(0, 64, 0);

    static HumanoidModel.ArmPose pose(Actor a, InteractionHand h) {
        ItemStack s = a.getItemInHand(h);
        if (s.isEmpty()) return HumanoidModel.ArmPose.EMPTY;
        if (a.getUsedItemHand() == h && a.isUsingItem()) {
            if (s.getUseAnimation() == UseAnim.BLOCK) return HumanoidModel.ArmPose.BLOCK;
            if (s.getUseAnimation() == UseAnim.BOW) return HumanoidModel.ArmPose.BOW_AND_ARROW;
        }
        return HumanoidModel.ArmPose.ITEM;
    }

    static void held(Actor a, Body m, PoseStack p, HumanoidArm arm, ItemStack s) {
        if (s.isEmpty()) return;
        boolean left = arm == HumanoidArm.LEFT;
        p.pushPose();
        m.translateToHand(arm, p);
        p.mulPose(Axis.XP.rotationDegrees(-90));
        p.mulPose(Axis.YP.rotationDegrees(180));
        p.translate((left ? -1 : 1) / 16F, 0.125F, -0.625F);
        int d = left ? -1 : 1;
        if (s.is(net.minecraft.world.item.Items.SHIELD)) { p.translate(0, 0.05F, d * 0.0F - 0.1F); p.mulPose(Axis.YP.rotationDegrees(90)); p.translate(0, 0, -d * 0.12F); }
        else if (s.is(net.minecraft.world.item.Items.BOW)) { p.translate(-1 / 16F, -2 / 16F, 2.5F / 16); p.mulPose(new org.joml.Quaternionf().rotationXYZ(-80 * Mth.DEG_TO_RAD, 260 * d * Mth.DEG_TO_RAD, -40 * d * Mth.DEG_TO_RAD)); p.scale(0.9F, 0.9F, 0.9F); }
        else if (s.getItem() instanceof BlockItem && !(picture(BuiltInRegistries.ITEM.getKey(s.getItem()).withPath(k -> "textures/item/" + k + ".png")) != null)) { p.translate(0, 2.5F / 16, 0); p.mulPose(new org.joml.Quaternionf().rotationXYZ(75 * Mth.DEG_TO_RAD, 45 * Mth.DEG_TO_RAD, 0)); p.scale(0.375F, 0.375F, 0.375F); }
        else if (s.getItem() instanceof TieredItem || s.is(net.minecraft.world.item.Items.STICK) || s.is(net.minecraft.world.item.Items.FISHING_ROD)) { p.translate(0, 4 / 16F, 0.5F / 16); p.mulPose(new org.joml.Quaternionf().rotationXYZ(0, -90 * d * Mth.DEG_TO_RAD, 55 * d * Mth.DEG_TO_RAD)); p.scale(0.85F, 0.85F, 0.85F); }
        else { p.translate(0, 3 / 16F, 1 / 16F); p.scale(0.55F, 0.55F, 0.55F); }
        item(s, p);
        p.popPose();
    }

    @SuppressWarnings({"unchecked", "rawtypes"}) static void other(Entity e) {
        PoseStack p = new PoseStack();
        p.translate(e.getX() - Raster.cam.x, e.getY() - Raster.cam.y, e.getZ() - Raster.cam.z);
        EntityModel m = ANIMALS.get(e.getType());
        if (m == null || !(e instanceof LivingEntity l)) {
            p.mulPose(Axis.YP.rotationDegrees(-e.getYRot()));
            float r = e.getBbWidth() / 2;
            Raster.box(p.last().pose(), Raster.cam, 0, 0, 0, new float[] {-r, 0, -r, r, e.getBbHeight(), r}, 0x8A6A44, 0, 0);
            return;
        }
        warp(e, p);
        p.mulPose(Axis.YP.rotationDegrees(180 - l.yBodyRot));
        p.scale(-1, -1, 1);
        if (e.getType() == EntityType.HORSE) p.scale(1.1F, 1.1F, 1.1F);
        if (e.getType() == EntityType.CAT) p.scale(0.8F, 0.8F, 0.8F);
        p.translate(0, -1.501F, 0);
        float pos = l.walkAnimation.position(1), speed = Math.min(1, l.walkAnimation.speed(1));
        m.young = l.isBaby();
        m.prepareMobModel(l, pos, speed, 1);
        m.setupAnim(l, pos, speed, l.tickCount + 1, Mth.wrapDegrees(l.yHeadRot - l.yBodyRot), l.getXRot());
        Pen pen = new Pen(picture(ResourceLocation.withDefaultNamespace("textures/entity/" + COATS.get(e.getType()) + ".png")), 0xA08060, true);
        m.renderToBuffer(p, pen, 0, 0, -1);
        pen.flush();
    }

    // ---- the film ----

    static final java.util.Set<String> TOLD = new HashSet<>();
    static void complain(String what, Throwable e) {
        while (e.getCause() != null && e instanceof java.lang.reflect.InvocationTargetException) e = e.getCause();
        StackTraceElement[] s = e.getStackTrace();
        String where = Arrays.stream(s).filter(x -> x.getClassName().startsWith("dev.skm4")).findFirst().map(Object::toString).orElse("?");
        if (TOLD.add(what + e.getClass() + where)) { OUT.println("! " + what + ": " + e + " at " + (s.length > 0 ? s[0] : "?") + " / " + where); if (System.getProperty("trace") != null) e.printStackTrace(OUT); }
    }
    static final PrintStream OUT = System.out;
    static Film film;
    static LabWorld level;
    static Camera camera;

    static final class Eye extends Camera {
        Vec3 at = Vec3.ZERO;
        @Override public Vec3 getPosition() { return at; }
        void put(View v) { at = v.pos(); setRotation(v.yaw(), v.pitch()); set(this, Camera.class, "position", at); }
    }

    static void open() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        set(null, net.neoforged.fml.loading.FMLEnvironment.class, "dist", net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        var mods = net.neoforged.fml.ModList.of(List.of(), List.of());
        set(mods, "indexedMods", Map.of());
        set(mods, "mods", List.of());
        set(mods, "sortedContainers", List.of());
        set(null, net.neoforged.fml.ModLoader.class, "modList", mods);
        net.minecraft.server.Bootstrap.bootStrap();
        var air = net.minecraft.core.Holder.direct(new net.neoforged.neoforge.fluids.FluidType(net.neoforged.neoforge.fluids.FluidType.Properties.create()));
        var number = net.minecraft.core.Holder.direct(new net.minecraft.world.entity.ai.attributes.RangedAttribute("lab", 1, 0, 1024));
        for (Field f : net.neoforged.neoforge.common.NeoForgeMod.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            if (!(f.get(null) instanceof net.neoforged.neoforge.registries.DeferredHolder<?, ?> h)) continue;
            String kind = h.getKey().registry().getPath();
            if (kind.equals("fluid_type")) set(h, "holder", air); else if (kind.equals("attribute")) set(h, "holder", number);
        }
        for (String j : System.getProperty("jars", "").split(";")) if (!j.isBlank()) JARS.add(new java.util.zip.ZipFile(j));
        Minecraft mc = make(Minecraft.class);
        set(null, Minecraft.class, "instance", mc);
        var options = make(net.minecraft.client.Options.class);
        OptionInstance<Integer> far = make(OptionInstance.class);
        set(far, "value", 10);
        set(options, "renderDistance", far);
        set(mc, "options", options);
        set(mc, "blockRenderer", make(Blocks2.class));
        set(mc, "itemRenderer", make(Items2.class));
        set(mc, "resourceManager", make(net.minecraft.server.packs.resources.ReloadableResourceManager.class));
        set(mc, "resourceManager", make(Files3.class));
        var game = make(net.minecraft.client.renderer.GameRenderer.class);
        camera = new Eye();
        set(game, "mainCamera", camera);
        set(mc, "gameRenderer", game);
        var sounds = make(Quiet.class);
        set(mc, "soundManager", sounds);
        level = make(LabWorld.class);
        LabWorld.chunks = make(LabWorld.Chunks.class);
        LabWorld.Chunks.some = make(net.minecraft.world.level.chunk.LevelChunk.class);
        flag(level, Level.class, "isClientSide", true);
        set(level, Level.class, "registryAccess", net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        set(level, Level.class, "random", net.minecraft.util.RandomSource.create(1));
        set(level, Level.class, "worldBorder", new net.minecraft.world.level.border.WorldBorder());
        set(level, Level.class, "levelData", new ClientLevelDataMaker().data);
        set(level, Level.class, "dimensionTypeRegistration", net.minecraft.core.Holder.direct(new net.minecraft.world.level.dimension.DimensionType(OptionalLong.empty(), true, false, false, true, 1, true, false, -64, 384, 384,
                net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD, net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0, new net.minecraft.world.level.dimension.DimensionType.MonsterSettings(false, true, net.minecraft.util.valueproviders.ConstantInt.of(0), 0))));
        set(mc, "level", level);
        set(mc, "entityRenderDispatcher", make(People.class));
        var window = make(com.mojang.blaze3d.platform.Window.class);
        number(window, "framebufferWidth", 1280); number(window, "framebufferHeight", 720); number(window, "guiScaledWidth", 640); number(window, "guiScaledHeight", 360);
        set(mc, "window", window);
        flag(null, Look.class, "pack", true);
        var me = make(net.minecraft.client.player.LocalPlayer.class);
        set(mc, "player", make(Me.class));
        com.mojang.blaze3d.systems.RenderSystem.initRenderThread();
        wide = new Body(false);
        slim = new Body(true);
        wings = new ElytraModel<>(ElytraModel.createLayer().bakeRoot());
        var layers = LayerDefinitions.createRoots();
        ANIMALS.put(EntityType.HORSE, new HorseModel<>(layers.get(ModelLayers.HORSE).bakeRoot()));
        ANIMALS.put(EntityType.COW, new CowModel<>(layers.get(ModelLayers.COW).bakeRoot()));
        ANIMALS.put(EntityType.SHEEP, new SheepModel<>(layers.get(ModelLayers.SHEEP).bakeRoot()));
        ANIMALS.put(EntityType.PIG, new PigModel<>(layers.get(ModelLayers.PIG).bakeRoot()));
        ANIMALS.put(EntityType.CAT, new CatModel<>(layers.get(ModelLayers.CAT).bakeRoot()));
        COATS.putAll(Map.of(EntityType.HORSE, "horse/horse_brown", EntityType.COW, "cow/cow", EntityType.SHEEP, "sheep/sheep", EntityType.PIG, "pig/pig", EntityType.CAT, "cat/tabby"));
        hand = Warp.class.getDeclaredMethod("hand", Warp.Prop.class, HumanoidArm.class, PlayerModel.class, LivingEntity.class, PoseStack.class, MultiBufferSource.class, int.class);
        fist = Warp.class.getDeclaredMethod("fist", HumanoidArm.class, PlayerModel.class, LivingEntity.class, PoseStack.class);
        blade = Warp.class.getDeclaredMethod("blade", PlayerModel.class, LivingEntity.class, PoseStack.class);
        for (var m : List.of(hand, fist, blade)) m.setAccessible(true);
    }

    /** The one who watches. */
    static final class Me extends net.minecraft.client.player.LocalPlayer {
        private Me() { super(null, null, null, null, null, false, false); }
        @Override public net.minecraft.client.resources.PlayerSkin getSkin() { return new net.minecraft.client.resources.PlayerSkin(dev.skm4.intro.SKM4Intro.id("textures/actor/pupil_c.png"), null, null, null, net.minecraft.client.resources.PlayerSkin.Model.WIDE, true); }
        @Override public float getYRot() { return 0; }
    }
    /** Everybody is in the picture already. */
    static final class People extends net.minecraft.client.renderer.entity.EntityRenderDispatcher {
        private People() { super(null, null, null, null, null, null, null); }
        @Override public <E extends Entity> void render(E e, double x, double y, double z, float yaw, float partial, PoseStack p, MultiBufferSource b, int light) {}
    }
    static final class Quiet extends net.minecraft.client.sounds.SoundManager {
        private Quiet() { super(null); }
        @Override public void play(net.minecraft.client.resources.sounds.SoundInstance s) {}
    }
    static final class Files3 extends net.minecraft.server.packs.resources.ReloadableResourceManager {
        private Files3() { super(null); }
        @Override public Optional<Resource> getResource(ResourceLocation at) { return new Files2().getResource(at); }
        @Override public java.io.BufferedReader openAsReader(ResourceLocation at) throws java.io.IOException { return getResource(at).orElseThrow().openAsReader(); }
    }
    static final class ClientLevelDataMaker { final net.minecraft.client.multiplayer.ClientLevel.ClientLevelData data = new net.minecraft.client.multiplayer.ClientLevel.ClientLevelData(net.minecraft.world.Difficulty.PEACEFUL, false, false); }

    static void roll() {
        Stage stage = Stage.survey(level, new Vec3(0.5, 64, 0.5));
        film = Film.open(dev.skm4.intro.Films.INTRO, new dev.skm4.intro.client.Set(level, stage, new Cast(level), "You", new Vec3(0.5, 64, 0.5)));
        StringBuilder b = new StringBuilder("scenes:");
        for (Scene s : film.scenes) b.append(String.format(" %s %.2f-%.2f", s.name, s.from, s.from + s.length));
        OUT.println(b);
    }

    static void draw(float t, int w, int h) {
        View v = film.frame(t, false);
        LabWorld.time = (long) film.sun(t);
        ((Eye) camera).put(v);
        Raster.begin(w, h, v, 0x6FA8E8);
        seen.clear();
        Pens pens = new Pens();
        // The meadow.
        if (v.pos().y < 130) {
            int cx = Mth.floor(v.pos().x + v.look().x * 14), cz = Mth.floor(v.pos().z + v.look().z * 14);
            var one = new org.joml.Matrix4f();
            float[] unit = {0, 0, 0, 1, 1, 1};
            for (int x = cx - 40; x <= cx + 40; x++) for (int z = cz - 40; z <= cz + 40; z++) Raster.box(one, new Vec3(x, 63, z), 0, 0, 0, unit, (x + z & 1) == 0 ? 0x7CB050 : 0x72A648, 0b111101, 1);
        }
        for (Entity e : List.copyOf(LabWorld.here)) if (!gone(e)) try { if (e instanceof Actor a) actor(a, pens); else other(e); } catch (RuntimeException x) { complain("entity " + e.getType(), x); }
        if (w > 8) for (boolean solid : new boolean[] {true, false}) {
            pens.solid = solid;
            try { film.draw(new WorldDraw(new PoseStack(), pens, camera, v.pos(), level, solid), t); } catch (RuntimeException | LinkageError x) { complain("draw", x); }
            pens.endBatch();
        }
    }

    static void save(String at) throws java.io.IOException {
        BufferedImage i = new BufferedImage(Raster.w, Raster.h, BufferedImage.TYPE_INT_RGB);
        i.setRGB(0, 0, Raster.w, Raster.h, Raster.px, 0, Raster.w);
        ImageIO.write(i, "png", new File(at));
    }

    /** What an actor is called in the track: the name of its skin and a number. */
    static String name(Actor a) { return a.getGameProfile().getName() + "#" + LabWorld.here.indexOf(a); }

    interface Show { void at(Actor a, float t); }
    record Move(String name, float from, float to, Show show) {}

    /** Along a line towards -z, the way the actor looks. */
    static Vec3 on(double way, double up) { return new Vec3(0.5, 64 + up, 0.5 - way); }

    static void moves(String folder, String only) throws Exception {
        List<Move> all = new ArrayList<>();
        float cycle = Gait.WALK / 1.3F;
        all.add(new Move("walk", 0, cycle, (a, t) -> a.put(on(1.3 * t, 0), 180).gesture(Moves.walk(1.3F * t, 1))));
        all.add(new Move("run", 0, Gait.RUN / 5, (a, t) -> a.put(on(5 * t, 0), 180).gesture(Moves.run(5 * t))));
        all.add(new Move("sprint", 0, Gait.RUN / 6, (a, t) -> a.put(on(6 * t, 0), 180).gesture(Stance.sprint(6 * t))));
        all.add(new Move("steps", 0, 2.4F, (a, t) -> { float w = 2.2F * Ease.smooth(t, 0.1F, 2.3F); a.put(on(w, 0), 180).gesture(Moves.steps(w, 2.2F, 0, Moves.idle(t, 0.3F))); }));
        all.add(new Move("sidestep", 0, 1.2F, (a, t) -> { float w = 0.8F * Ease.smooth(t, 0.1F, 1.1F); a.put(on(w, 0), 90).gesture(Moves.steps(w, 0.8F, -90, Moves.idle(t, 0.3F))); }));
        for (int i = 0; i < 4; i++) { float seed = new float[] {0.3F, 0.1F, 0.2F, 0.7F}[i]; all.add(new Move("idle" + i, 0, 6, (a, t) -> a.put(on(0, 0), 180).gesture(Moves.idle(t, seed)))); }
        all.add(new Move("leap", -0.4F, 1.1F, (a, t) -> a.put(on(0, Moves.hop(t, 0.5F, 0.7F)), 180).gesture(Moves.leap(t, 0.5F))));
        for (int i = 0; i < 4; i++) { int k = i; all.add(new Move("dance" + i, 0, 4 * Moves.BEAT, (a, t) -> a.put(on(0, 0), 180).gesture(Moves.dance(t, k)))); }
        all.add(new Move("wave", 0, 0.6F, (a, t) -> a.put(on(0, 0), 180).gesture(Moves.both(Moves.idle(t, 0.3F), Moves.wave(t)))));
        all.add(new Move("cheer", 0, 0.5F, (a, t) -> a.put(on(0, 0), 180).gesture(Moves.both(Moves.idle(t, 0.3F), Moves.cheer(t)))));
        all.add(new Move("hammer", -0.55F, 0.45F, (a, t) -> a.put(on(0, 0), 180).hold(new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE), null).gesture(Moves.both(Moves.idle(t, 0.3F), Moves.hammer(Moves.blow(t))))));
        all.add(new Move("slash", -0.55F, 0.45F, (a, t) -> a.put(on(0, 0), 180).hold(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD), null).gesture(Moves.both(Moves.idle(t, 0.3F), Moves.slash(Moves.blow(t))))));
        all.add(new Move("thrust", -0.55F, 0.45F, (a, t) -> a.put(on(0, 0), 180).hold(new ItemStack(net.minecraft.world.item.Items.IRON_SWORD), null).gesture(Moves.both(Moves.idle(t, 0.3F), Moves.thrust(Moves.blow(t))))));
        all.add(new Move("sit", 0, 4, (a, t) -> a.put(on(0, 0), 180).gesture(Moves.sit(t, 0))));
        all.add(new Move("ride", 0, 0.7F, (a, t) -> { float p = t / 0.7F * Mth.TWO_PI; a.put(on(0, 0.9 + 0.15 * Mth.sin(p)), 180).gesture(Moves.ride(Mth.sin(p - 0.7F), Mth.cos(p - 0.3F))); }));
        all.add(new Move("fall", 0, 0.42F, (a, t) -> a.put(on(0, 0.7), 180).gesture(Moves.fall(t))));
        all.add(new Move("tuck", 0, 1, (a, t) -> a.put(on(0, 0.4), 180).gesture(Moves.tuck(t)).turn(180 * t, 0, 0, 0.9F)));
        Cast cast = new Cast(level);
        Actor who = cast.actor("pupil_a", false);
        int w = 190, h = 200, n = 12;
        Files.createDirectories(Path.of(folder));
        for (Move m : all) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(m.name)) continue;
            BufferedImage row = new BufferedImage(w * n, h * 2, BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < n; i++) for (int side = 0; side < 2; side++) {
                float t = Mth.lerp(i / (float) (m.to < 5 && m.name.matches("steps|sidestep|leap|hammer|slash|thrust|tuck") ? n - 1 : n), m.from, m.to);
                who.hold(null, null);
                m.show.at(who, t);
                Vec3 at = new Vec3(who.getX(), 65.05, who.getZ()), eye = side == 0 ? at.add(-4.6, 0.25, 0) : at.add(-2.4, 0.7, -3.9);
                View v = View.at(eye, at, 38);
                ((Eye) camera).put(v);
                Raster.begin(w, h, v, 0x6FA8E8);
                seen.clear();
                float[] tile = {0, 0, 0, 0.5F, 0.5F, 0.5F};
                for (int x = -6; x < 8; x++) for (int z = -10; z < 8; z++) { double zz = Math.floor(at.z * 2) / 2 + z * 0.5; Raster.box(new org.joml.Matrix4f(), new Vec3(x * 0.5, 63.5, zz), 0, 0, 0, tile, ((x + (int) Math.round(zz * 2)) & 1) == 0 ? 0x7CB050 : 0x5E8F3C, 0b111101, 1); }
                actor(who, new Pens());
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) row.setRGB(i * w + x, side * h + y, Raster.px[y * w + x]);
            }
            var g = row.createGraphics();
            g.setColor(java.awt.Color.YELLOW);
            g.setFont(new java.awt.Font("Arial", java.awt.Font.BOLD, 18));
            g.drawString(m.name, 6, 18);
            ImageIO.write(row, "png", new File(folder, m.name + ".png"));
        }
    }

    public static void main(String[] a) throws Exception {
        open();
        switch (a[0]) {
            case "frames" -> {
                roll();
                float from = Float.parseFloat(a[1]), to = Float.parseFloat(a[2]), fps = Float.parseFloat(a[3]);
                Files.createDirectories(Path.of(a[6]));
                int n = 0;
                for (int i = 0; from + i / fps < to; i++, n++) { draw(from + i / fps, Integer.parseInt(a[4]), Integer.parseInt(a[5])); save(a[6] + String.format("/%06d.png", Math.round((from + i / fps) * 1000))); }
                OUT.println(n + " pictures");
            }
            case "track" -> {
                roll();
                float from = Float.parseFloat(a[1]), to = Float.parseFloat(a[2]), fps = Float.parseFloat(a[3]);
                try (var out = new java.io.BufferedWriter(new java.io.FileWriter(a[4]))) {
                    for (int i = 0; from + i / fps < to; i++) {
                        float t = from + i / fps;
                        draw(t, 8, 8);
                        for (Seen s : seen) {
                            StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "%.4f\t%s\t%s\t%.4f\t%.4f\t%.4f\t%.2f", t, film.at(t).name, name(s.who), s.who.getX() - BASE.x, s.who.getY() - BASE.y, s.who.getZ() - BASE.z, s.who.yBodyRot));
                            for (Vector3f f : s.feet) b.append(String.format(Locale.ROOT, "\t%.4f\t%.4f\t%.4f", f.x, f.y, f.z));
                            float low = 1.0e9F, high = -1.0e9F;
                            for (Vector3f f : s.all) { low = Math.min(low, f.y); high = Math.max(high, f.y); }
                            b.append(String.format(Locale.ROOT, "\t%.4f\t%.4f", low, high));
                            out.write(b.append('\n').toString());
                        }
                    }
                }
            }
            case "moves" -> moves(a[1], a.length > 2 ? a[2] : "");
            default -> throw new IllegalArgumentException(a[0]);
        }
        System.exit(0);
    }
}
