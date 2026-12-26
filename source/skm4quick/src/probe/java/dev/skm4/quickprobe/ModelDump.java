package dev.skm4.quickprobe;

import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Test only (-Dskm4quick.dump=file): one line per model with a number made from all its faces, to prove that two starts give the same models. */
final class ModelDump {
    private static final Map<String, String> SPRITES = new TreeMap<>();

    static void write(String file, Map<ModelResourceLocation, BakedModel> models) {
        Map<String, BakedModel> sorted = new TreeMap<>();
        models.forEach((k, v) -> sorted.put(k.toString(), v));
        Map<BakedModel, String> seen = new IdentityHashMap<>();
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of(file)))) {
            sorted.forEach((k, m) -> out.println(k + "\t" + seen.computeIfAbsent(m, ModelDump::sum)));
        } catch (Exception e) {
            Probe.LOG.error("Model dump failed", e);
        }
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(Path.of(file + ".sprites")))) {
            SPRITES.forEach((k, v) -> out.println(k + "\t" + v));
        } catch (Exception e) {
            Probe.LOG.error("Sprite dump failed", e);
        }
        Probe.LOG.info("Model dump done: {} models, {} different ones", sorted.size(), seen.size());
    }

    private static String sum(BakedModel m) {
        long h = 0;       // a sum: the game itself lists the faces of item models in a different order at every start
        int faces = 0;
        String bad = "";
        for (int i = -1; i < 6; i++) {
            try {
                for (BakedQuad q : m.getQuads(null, i < 0 ? null : Direction.values()[i], RandomSource.create(42), ModelData.EMPTY, null)) {
                    long one = i + 2;
                    int[] data = q.getVertices();
                    TextureAtlasSprite s = q.getSprite();
                    for (int n = 0; n < data.length; n++) {
                        int v = data[n];
                        // place inside the picture, not on the whole sheet: the sheet can be arranged differently at every start
                        if (n % 8 == 4) v = Math.round((Float.intBitsToFloat(v) - s.getU0()) / (s.getU1() - s.getU0()) * 4096);
                        if (n % 8 == 5) v = Math.round((Float.intBitsToFloat(v) - s.getV0()) / (s.getV1() - s.getV0()) * 4096);
                        one = one * 31 + v;
                    }
                    SPRITES.put(s.contents().name().toString() + " " + s.contents().width() + "x" + s.contents().height(), s.getX() + "," + s.getY());
                    one = one * 31 + q.getTintIndex();
                    one = one * 31 + (q.getDirection() == null ? 9 : q.getDirection().ordinal());
                    one = one * 31 + (q.isShade() ? 1 : 0);
                    one = one * 31 + q.getSprite().contents().name().hashCode();
                    h += one * one + one;
                    faces++;
                }
            } catch (Throwable t) {
                bad = " " + t.getClass().getSimpleName();
            }
        }
        String icon;
        try { icon = m.getParticleIcon().contents().name().toString(); } catch (Throwable t) { icon = "?"; }
        String flags;
        try { flags = "" + m.useAmbientOcclusion() + m.isGui3d() + m.usesBlockLight() + m.isCustomRenderer(); } catch (Throwable t) { flags = "?"; }
        return m.getClass().getName() + " " + faces + " " + Long.toHexString(h) + " " + icon + " " + flags + bad;
    }
}
