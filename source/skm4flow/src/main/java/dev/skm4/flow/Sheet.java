package dev.skm4.flow;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/**
 * One sheet with every surface of the special entrances, put together from the pictures of the game whenever resource packs are loaded, so that a whole scene is one kind to
 * draw. Every surface lies there four times by four, 64 pixels wide: a side of up to three blocks finds its pixels without being cut.
 */
final class Sheet {
    static final int SIZE = 1024, CELL = 64, ROW = SIZE / CELL;
    /** The first two rows: our own pictures (parts.png) in the corner, and after it the blocks that scenes stand on. */
    static final int FIRST = 2 * ROW, HERE = 2, HERES = ROW - 2;

    /** The block under the scene that is being drawn. */
    static int here;

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Flow.ID, "pixels");
    private static RenderType solid, soft;
    private static DynamicTexture texture;
    private static final Map<ResourceLocation, Integer> GROUNDS = new LinkedHashMap<>();
    private static int next;

    private Sheet() {}

    static RenderType solid() { return solid == null ? solid = RenderType.entityCutoutNoCull(ID) : solid; }

    static RenderType soft() { return soft == null ? soft = RenderType.entityTranslucent(ID) : soft; }

    /** A picture by its name, like block/dirt: its width, its height, and then the pixels as argb. */
    interface Loader { int[] load(String name) throws IOException; }

    static void register(IEventBus bus) {
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(new SimplePreparableReloadListener<int[]>() {
            @Override protected int[] prepare(ResourceManager files, ProfilerFiller profiler) {
                return stitch(name -> read(files, name.equals("parts") ? ResourceLocation.fromNamespaceAndPath(Flow.ID, "textures/fx/parts.png") : ResourceLocation.withDefaultNamespace("textures/" + name + ".png")));
            }

            @Override protected void apply(int[] pixels, ResourceManager files, ProfilerFiller profiler) { fill(pixels); }
        }));
    }

    private static void fill(int[] pixels) {
        if (texture == null) Minecraft.getInstance().getTextureManager().register(ID, texture = new DynamicTexture(SIZE, SIZE, false));
        NativeImage image = texture.getPixels();
        if (image == null) return;
        for (int i = 0; i < pixels.length; i++) image.setPixelRGBA(i % SIZE, i / SIZE, swap(pixels[i]));
        texture.upload();
        GROUNDS.clear();
        next = 0;
    }

    /** Between argb and the abgr of the game's pictures. */
    private static int swap(int c) { return c & 0xFF00FF00 | c >> 16 & 255 | (c & 255) << 16; }

    private static int[] read(ResourceManager files, ResourceLocation at) throws IOException {
        try (InputStream in = files.getResourceOrThrow(at).open(); NativeImage image = NativeImage.read(in)) {
            int w = image.getWidth(), h = image.getHeight();
            int[] out = new int[2 + w * h];
            out[0] = w;
            out[1] = h;
            for (int i = 0; i < w * h; i++) out[2 + i] = swap(image.getPixelRGBA(i % w, i / w));
            return out;
        }
    }

    /** The place of the block one stands on here: broken ground looks like the ground. */
    static int under(BlockPos at) {
        Minecraft mc = Minecraft.getInstance();
        var state = mc.level == null ? null : mc.level.getBlockState(at);
        if (state == null || state.isAir() || texture == null || texture.getPixels() == null) return Tex.DIRT.cell;
        ResourceLocation name = mc.getBlockRenderer().getBlockModelShaper().getParticleIcon(state).contents().name();
        Integer known = GROUNDS.get(name);
        if (known != null) return known;
        try {
            int[] image = read(mc.getResourceManager(), name.withPath(p -> "textures/" + p + ".png"));
            int cell = HERE + next++ % HERES;
            GROUNDS.values().removeIf(c -> c == cell);
            for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) texture.getPixels().setPixelRGBA(cell % ROW * CELL + x, cell / ROW * CELL + y, swap(0xFF000000 | tile(image, 0, 1, x, y)));
            texture.upload();
            GROUNDS.put(name, cell);
            return cell;
        } catch (IOException | RuntimeException e) {
            GROUNDS.put(name, Tex.DIRT.cell);
            return Tex.DIRT.cell;
        }
    }

    /** A pixel of a surface that repeats every sixteen; frame of `frames` that lie under one another. Larger pictures of a pack are taken down to sixteen. */
    private static int tile(int[] image, int frame, int frames, int x, int y) {
        int w = image[0], tall = Math.max(1, image[1] / w), f = frame * tall / frames;
        return image[2 + (f * w + (y & 15) * w / 16) * w + (x & 15) * w / 16];
    }

    static int[] stitch(Loader files) {
        int[] out = new int[SIZE * SIZE];
        RandomSource r = RandomSource.create(16);
        int[] grain = new int[256];
        for (int i = 0; i < 256; i++) { int v = r.nextInt(100), g = v < 34 ? 255 : v < 68 ? 246 : v < 89 ? 235 : 222; grain[i] = 0xFF000000 | g * 0x10101; }
        try {
            int[] own = files.load("parts");
            for (int i = 0; i < own[0] * own[1]; i++) out[i / own[0] * SIZE + i % own[0]] = own[2 + i];
        } catch (IOException | RuntimeException e) {
            Flow.LOG.warn("[SKM4 Flow] no parts.png for the sheet", e);
        }
        for (Tex t : Tex.values()) for (int f = 0; f < t.frames; f++) {
            int[] image = null;
            if (!t.name.isEmpty()) try {
                image = files.load(t.file(f));
                if (t == Tex.PORTAL) image = grey(image);
            } catch (IOException | RuntimeException e) {
                Flow.LOG.warn("[SKM4 Flow] no picture {} for the sheet", t.file(f));
            }
            int cell = t.cell + f, x0 = cell % ROW * CELL, y0 = cell / ROW * CELL;
            for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++)
                out[(y0 + y) * SIZE + x0 + x] = image == null ? t.card ? 0 : grain[(y & 15) * 16 + (x & 15)]
                        : t.card ? image[2 + y * image[1] / CELL * image[0] + x * image[0] / CELL] : tile(image, f, t.frames, x, y);
        }
        return out;
    }

    /** Without its colour and as bright as it gets, to be given another. */
    private static int[] grey(int[] image) {
        int most = 1;
        for (int i = 2; i < image.length; i++) most = Math.max(most, bright(image[i]));
        int[] out = image.clone();
        for (int i = 2; i < image.length; i++) out[i] = 0xFF000000 | Math.min(255, bright(image[i]) * 255 / most) * 0x10101;
        return out;
    }

    private static int bright(int c) { return ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 4 + (c & 255) * 2) / 9; }
}
