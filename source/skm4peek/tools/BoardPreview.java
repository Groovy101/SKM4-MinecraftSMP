package dev.skm4.peek.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.peek.Board;
import dev.skm4.peek.Board.Tile;
import dev.skm4.peek.Kind;
import dev.skm4.peek.PanelLayout;
import dev.skm4.peek.PanelLayout.Op;
import dev.skm4.peek.Words;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipFile;

/** Paints boards into pictures without the game, laid out by the real {@link BoardSheet}: bash tools/check.sh FOLDER, with GAME = the jar of the game's own pictures, one of NeoForge, and the resources folder of SKM4 Core, with ; between them. */
public final class BoardPreview {
    private static final int K = 4, RIM = 5;
    private static final List<ZipFile> JARS = new ArrayList<>();
    private static final List<File> FOLDERS = new ArrayList<>();
    private static final Map<String, String> WORDS = new HashMap<>();
    private static final Map<UUID, String> NAMES = new HashMap<>();
    private static final int[] WIDE = new int[256];
    private static BufferedImage letters;

    private static byte[] file(String path) throws IOException {
        for (File f : FOLDERS) if (new File(f, path).exists()) return Files.readAllBytes(new File(f, path).toPath());
        for (ZipFile z : JARS) if (z.getEntry(path) != null) try (var in = z.getInputStream(z.getEntry(path))) { return in.readAllBytes(); }
        return null;
    }

    private static BufferedImage picture(String space, String path) {
        try {
            byte[] b = file("assets/" + space + "/textures/" + path + ".png");
            return b == null ? null : ImageIO.read(new ByteArrayInputStream(b));
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static JsonObject json(String path) {
        try {
            byte[] b = file(path);
            return b == null ? null : JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    private static final BoardSheet.Reader READER = new BoardSheet.Reader() {
        @Override
        public String read(Words w) {
            String s = WORDS.get(w.key());
            if (s == null) throw new IllegalStateException("no word for " + w.key());
            Object[] args = new Object[6];
            Arrays.fill(args, "...");
            for (int i = 0; i < w.args().size(); i++) args[i] = WORDS.getOrDefault(w.args().get(i), w.args().get(i));
            return String.format(s, args);
        }

        @Override public int width(String s) { int n = 0; for (char c : s.toCharArray()) n += WIDE[c & 255]; return n; }
        @Override public String name(UUID who) { return NAMES.get(who); }
        @Override public String item(Item item) { return WORDS.get(item.getDescriptionId()); }
        @Override public String kind(Kind kind) { return WORDS.get("skm4peek.kind." + kind.name().toLowerCase(java.util.Locale.ROOT)); }
        @Override public ItemStack icon(Kind kind) { return kind.icon(); }
    };

    // ---- the painter: what PanelPainter does, on a picture -------------------------------------------------------------

    private static BufferedImage out;

    private static void dot(int x, int y, int argb) {
        if (x < 0 || y < 0 || x >= out.getWidth() || y >= out.getHeight() || argb >>> 24 == 0) return;
        int under = out.getRGB(x, y), c = 0xFF000000;
        float a = (argb >>> 24) / 255F;
        for (int s = 0; s < 24; s += 8) c |= Math.round((under >> s & 255) * (1 - a) + (argb >> s & 255) * a) << s;
        out.setRGB(x, y, c);
    }

    private static void fill(float x, float y, float w, float h, int from, int to) {
        int y0 = Math.round(y * K), y1 = Math.round((y + h) * K);
        for (int j = y0; j < y1; j++) {
            float t = (j - y0 + 0.5F) / (y1 - y0);
            int c = 0;
            for (int s = 0; s < 32; s += 8) c |= Math.round((from >>> s & 255) * (1 - t) + (to >>> s & 255) * t) << s;
            for (int i = Math.round(x * K); i < Math.round((x + w) * K); i++) dot(i, j, c);
        }
    }

    private static void part(BufferedImage p, float x, float y, float w, float h, float u, float v, float uw, float vh) {
        int x0 = Math.round(x * K), x1 = Math.round((x + w) * K), y0 = Math.round(y * K), y1 = Math.round((y + h) * K);
        for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) dot(i, j, p.getRGB(Math.clamp((int) (u + (i - x0 + 0.5F) / (x1 - x0) * uw), 0, p.getWidth() - 1), Math.clamp((int) (v + (j - y0 + 0.5F) / (y1 - y0) * vh), 0, p.getHeight() - 1)));
    }

    /** Laid as the game lays it: corners as they are, the pieces between them again and again. */
    private static void sprite(ResourceLocation id, float x, float y, float w, float h) {
        String path = "gui/sprites/" + id.getPath();
        BufferedImage p = picture(id.getNamespace(), path);
        if (p == null) throw new IllegalStateException("no picture " + id);
        JsonObject meta = json("assets/" + id.getNamespace() + "/textures/" + path + ".png.mcmeta"), s = meta == null ? null : meta.getAsJsonObject("gui").getAsJsonObject("scaling");
        if (s == null || !s.get("type").getAsString().equals("nine_slice")) {
            part(p, x, y, w, h, 0, 0, p.getWidth(), p.getHeight());
            return;
        }
        int[] b = new int[4];
        var border = s.get("border");
        String[] sides = {"left", "top", "right", "bottom"};
        for (int i = 0; i < 4; i++) b[i] = border.isJsonObject() ? border.getAsJsonObject().get(sides[i]).getAsInt() : border.getAsInt();
        int sw = s.get("width").getAsInt(), sh = s.get("height").getAsInt();
        float l = Math.min(b[0], w / 2), r = Math.min(b[2], w / 2), t = Math.min(b[1], h / 2), d = Math.min(b[3], h / 2);
        float[][] xs = {{0, l, 0, l}, {l, w - l - r, l, sw - l - r}, {w - r, r, sw - r, r}}, ys = {{0, t, 0, t}, {t, h - t - d, t, sh - t - d}, {h - d, d, sh - d, d}};
        for (float[] j : ys) for (float[] i : xs) for (float dy = 0; dy < j[1]; dy += j[3]) for (float dx = 0; dx < i[1]; dx += i[3]) {
            float pw = Math.min(i[3], i[1] - dx), ph = Math.min(j[3], j[1] - dy);
            part(p, x + i[0] + dx, y + j[0] + dy, pw, ph, i[2], j[2], pw, ph);
        }
    }

    private static void item(ItemStack stack, float x, float y) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getPath().equals("player_head")) {
            BufferedImage p = picture("minecraft", "entity/player/wide/steve");
            part(p, x + 2, y + 2, 12, 12, 8, 8, 8, 8);
            return;
        }
        String model = id.getNamespace() + ":item/" + id.getPath();
        for (int i = 0; i < 6 && model != null; i++) {
            ResourceLocation m = ResourceLocation.parse(model);
            JsonObject o = json("assets/" + m.getNamespace() + "/models/" + m.getPath() + ".json");
            if (o == null) return;
            if (o.has("textures")) for (String k : List.of("layer0", "all", "front", "side", "texture", "top", "particle")) {
                var t = o.getAsJsonObject("textures").get(k);
                if (t == null || t.getAsString().startsWith("#")) continue;
                ResourceLocation at = ResourceLocation.parse(t.getAsString());
                BufferedImage p = picture(at.getNamespace(), at.getPath());
                if (p == null) continue;
                boolean block = !k.equals("layer0");
                part(p, x + (block ? 2 : 0), y + (block ? 2 : 0), block ? 12 : 16, block ? 12 : 16, 0, 0, 16, 16);
                return;
            }
            model = o.has("parent") ? o.get("parent").getAsString() : null;
        }
    }

    private static void text(PanelLayout.Text t, float dx, float dy) {
        for (int pass = 0; pass < 2; pass++) {
            float x = t.x() + dx + (1 - pass) * t.scale(), y = t.y() + dy + (1 - pass) * t.scale();
            int c = pass == 1 ? t.colour() : t.colour() & 0xFF000000 | t.colour() >> 2 & 0x3F3F3F;
            for (char ch : t.text().toCharArray()) {
                for (int j = 0; j < 8; j++) for (int i = 0; i < 8; i++) if (letters.getRGB(ch % 16 * 8 + i, (ch & 255) / 16 * 8 + j) >>> 24 > 100) fill(x + i * t.scale(), y + j * t.scale(), t.scale(), t.scale(), c, c);
                x += WIDE[ch & 255] * t.scale();
            }
        }
    }

    private static BufferedImage paint(Board board, String name) throws IOException {
        BoardSheet s = new BoardSheet(board, READER, -1);
        PanelLayout l = s.out;
        out = new BufferedImage((l.width + 2 * RIM + 8) * K, (l.height + 2 * RIM + 8) * K, BufferedImage.TYPE_INT_RGB);
        BufferedImage ground = picture("minecraft", "block/smooth_sandstone_top") == null ? picture("minecraft", "block/sandstone_top") : picture("minecraft", "block/smooth_sandstone_top");
        for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) out.setRGB(x, y, ground.getRGB(x / 12 % 16, y / 12 % 16));
        int o = RIM + 4;
        for (int i = 0; i < 4; i++) {
            int c = 40 + 175 * i / 3 << 24 | board.kind().colour, a = o - 4 + i, w = l.width + 8 - 2 * i, h = l.height + 8 - 2 * i;
            fill(a, a, w, 1, c, c);
            fill(a, a + h - 1, w, 1, c, c);
            fill(a, a + 1, 1, h - 2, c, c);
            fill(a + w - 1, a + 1, 1, h - 2, c, c);
        }
        for (Op op : l.ops) {
            float x = op.x() / PanelLayout.Q + o, y = op.y() / PanelLayout.Q + o, w = op.w() / PanelLayout.Q, h = op.h() / PanelLayout.Q;
            if (op.type() == Op.FILL) fill(x, y, w, h, op.colour(), op.colour2());
            else sprite(l.textures.get(op.texture()), x, y, w, h);
        }
        if (l.doll != null) front(picture("minecraft", "entity/player/wide/steve"), l.doll.x() + 4 + o, l.doll.y() + 4 + o);
        if (l.look != null) for (int i = 0; i < 512; i++) {
            int c = Board.pixel(l.look.pixels(), i);
            fill(l.look.x() + o + i % 16 * l.look.size(), l.look.y() + o + i / 16 * l.look.size(), l.look.size(), l.look.size(), c, c);
        }
        for (PanelLayout.Head h : l.heads) for (int u = 8; u <= 40; u += 32) part(picture("minecraft", "entity/player/wide/steve"), h.x() + o, h.y() + o, h.size(), h.size(), u, 8, 8, 8);
        for (PanelLayout.Drawn d : l.drawn) item(d.item(), d.x() + o, d.y() + o);
        for (PanelLayout.Text t : l.texts) text(t, o, o);
        if (s.handX >= 0) {
            BufferedImage bits = ImageIO.read(new File("src/main/resources/assets/skm4peek/textures/bits.png"));
            part(bits, s.handX + o, s.handY + o, 11, 14, 0, 32, 11, 14);
        }
        ImageIO.write(out, "png", new File(FOLDER, name + ".png"));
        System.out.println(name + ": " + l.width + " x " + l.height + ", " + l.ops.size() + " steps");
        return out;
    }

    private static final int[][] PARTS = {{4, 0, 8, 8, 8, 8, 40, 8}, {4, 8, 8, 12, 20, 20, 20, 36}, {0, 8, 4, 12, 44, 20, 44, 36}, {12, 8, 4, 12, 36, 52, 52, 52}, {4, 20, 4, 12, 4, 20, 4, 36}, {8, 20, 4, 12, 20, 52, 4, 52}};

    private static void front(BufferedImage skin, float x, float y) {
        for (int[] p : PARTS) for (int k = 4; k <= 6; k += 2) part(skin, x + p[0] * 3, y + p[1] * 3, p[2] * 3, p[3] * 3, p[k], p[k + 1], p[2], p[3]);
    }

    private static byte[] look(BufferedImage skin) {
        byte[] l = new byte[Board.LOOK_BYTES];
        for (int[] p : PARTS) for (int k = 4; k <= 6; k += 2) for (int j = 0; j < p[3]; j++) for (int i = 0; i < p[2]; i++) {
            int c = skin.getRGB(p[k] + i, p[k + 1] + j), at = ((p[1] + j) * 16 + p[0] + i) * 2, v = (c >> 19 & 31) << 11 | (c >> 10 & 63) << 5 | c >> 3 & 31;
            if (c >>> 24 < 128) continue;
            if (v == 0) v = 1;
            l[at] = (byte) (v >> 8);
            l[at + 1] = (byte) v;
        }
        return l;
    }

    // ---- the boards ------------------------------------------------------------------------------------------------------

    private static File FOLDER;

    private static Words w(String key, String... args) { return new Words(key, List.of(args)); }
    private static Tile b(String key, String... args) { return Tile.button(w(key, args), null); }
    private static Tile goods(String id, String price) { return new Tile(Tile.ITEM, null, price == null ? null : w("skm4core.peek.rm", price), BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), 1, null, 0); }

    private static Board video(int chunks, int at) {
        return new Board(Kind.SETTINGS, w("options.videoTitle"), 1, List.of(Tile.button(w("options.graphics"), w("options.graphics.fancy")), Tile.slider(w("options.renderDistance"), w("options.chunks", "" + chunks), (chunks - 2) / 30.0),
                Tile.slider(w("options.simulationDistance"), w("options.chunks", "6"), 0.1), Tile.toggle(w("options.vsync"), false), Tile.slider(w("options.framerateLimit"), w("options.framerate", "120"), 0.44),
                Tile.toggle(w("options.viewBobbing"), true), Tile.button(w("options.guiScale"), w(Words.NUMBER, "3")), Tile.slider(w("options.gamma"), w(Words.NUMBER, "50%"), 0.5), Tile.toggle(w("options.entityShadows"), true)), at, null);
    }

    public static void main(String[] args) throws Exception {
        FOLDER = new File(args[0]);
        for (String s : args[1].split(";")) if (s.endsWith("jar")) JARS.add(new ZipFile(s));
        for (String s : args[1].split(";")) if (!s.endsWith("jar")) FOLDERS.add(new File(s));
        FOLDERS.add(new File("src/main/resources"));
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        for (String space : List.of("minecraft", "neoforge", "skm4core", "skm4peek")) {
            JsonObject o = json("assets/" + space + "/lang/en_us.json");
            if (o != null) for (var e : o.entrySet()) WORDS.put(e.getKey(), e.getValue().getAsString());
        }
        letters = new BufferedImage(128, 128, 2);
        letters.getGraphics().drawImage(picture("minecraft", "font/ascii"), 0, 0, null);
        for (int c = 0; c < 256; c++) {
            int wide = -1;
            for (int i = 0; i < 64; i++) if (letters.getRGB(c % 16 * 8 + i % 8, c / 16 * 8 + i / 8) >>> 24 > 100) wide = Math.max(wide, i % 8);
            WIDE[c] = c == 32 ? 4 : wide + 2;
        }
        UUID ali = UUID.nameUUIDFromBytes("Ali".getBytes());
        NAMES.put(ali, "Cikgu_Aminah");
        Map<String, Board> all = new java.util.LinkedHashMap<>();
        all.put("options-1", video(8, 1));
        all.put("options-2", video(16, 1));
        all.put("options-3", video(32, 1));
        all.put("options-low", video(12, 7));
        all.put("options-main", new Board(Kind.SETTINGS, w("options.title"), 2, List.of(Tile.slider(w("options.fov"), w("options.fov.min"), 0.5), b("options.online"), b("options.skinCustomisation"), b("options.sounds"), b("options.video"), b("options.controls"),
                b("options.language"), b("options.chat"), b("options.resourcepack"), b("options.accessibility"), b("options.telemetry"), b("options.credits_and_attribution"), b("gui.done")), 3, null));
        all.put("pause", new Board(Kind.PAUSE, w("menu.game"), 2, List.of(b("menu.returnToGame"), b("gui.advancements"), b("gui.stats"), b("menu.options"), b("screen.skm4core.keys.open"), b("fml.menu.mods"), b("menu.disconnect"), b("screen.skm4core.skin.open")), 7, null));
        all.put("trader", new Board(Kind.TRADER, w("entity.skm4core.trader"), 6, List.of(goods("elytra", "2500"), goods("netherite_ingot", "400"), goods("totem_of_undying", "350"), goods("diamond", "80"), goods("golden_apple", null), goods("ender_pearl", "15"),
                goods("name_tag", "25"), goods("saddle", "30"), goods("nautilus_shell", null), goods("experience_bottle", "8.50"), goods("lapis_lazuli", "5"), goods("spyglass", "40")), 2, null));
        List<Tile> food = new ArrayList<>();
        String[] ids = "bread apple cookie melon_slice baked_potato cooked_beef cooked_chicken cooked_cod carrot pumpkin_pie mushroom_stew rabbit_stew sweet_berries glow_berries honey_bottle milk_bucket cooked_salmon beetroot_soup dried_kelp golden_carrot cake cooked_mutton cooked_porkchop cooked_rabbit".split(" ");
        for (int i = 0; i < ids.length; i++) food.add(goods(ids[i], i * 7 % 13 + 2 + (i % 3 == 0 ? ".50" : "")));
        all.put("canteen", new Board(Kind.CANTEEN, w("skm4core.peek.canteen"), 6, food, 9, null));
        List<Tile> aid = new ArrayList<>(food.subList(0, 13));
        aid.add(b("skm4core.peek.treat"));
        all.put("nurse", new Board(Kind.NURSE, w("skm4core.peek.nurse"), 6, aid, 13, null));
        String t = "skm4core.peek.wardrobe.";
        List<Tile> slots = List.of(b(t + "skin"), b(t + "cape"), b(t + "wind"), b(t + "reveal"), b(t + "mark"), b(t + "special"));
        all.put("wardrobe-skin", new Board(Kind.WARDROBE, w("skm4core.peek.wardrobe"), 1, slots, 0, look(picture("minecraft", "entity/player/wide/sunny"))));
        List<Tile> reveal = new ArrayList<>(slots);
        reveal.set(3, Tile.button(w(t + "reveal"), w("skm4core.peek.entrance.lionhead")));
        all.put("wardrobe-entrance", new Board(Kind.WARDROBE, w("skm4core.peek.wardrobe"), 1, reveal, 3, null));
        List<Tile> places = new ArrayList<>();
        for (int i = 1; i <= 7; i++) places.add(Tile.button(w("skm4core.peek.stop", "" + i), i == 3 ? w("skm4core.peek.picked") : null));
        for (int i = 0; i < 4; i++) places.add(Tile.NOTHING);
        places.add(b("skm4core.peek.go"));
        places.add(b("gui.cancel"));
        all.put("gerak", new Board(Kind.RIDE, w("skm4core.peek.gerak"), 2, places, 2, null));
        List<Tile> tab = new ArrayList<>(List.of(new Tile(Tile.HEAD, null, null, null, 1, ali, 0), b("skm4core.peek.gerak"), b("skm4core.peek.hahamove"), b("skm4core.peek.wardrobe"), b("skm4core.peek.introduction")));
        all.put("tab-player", new Board(Kind.PLAYERS, w("skm4core.peek.players"), 2, tab, 0, null));
        all.put("tab-button", new Board(Kind.PLAYERS, w("skm4core.peek.players"), 2, tab.subList(1, 5), 1, null));
        // Side by side at the size they have in the world from five blocks away, on a screen 1080 high
        BufferedImage far = new BufferedImage(1000, 560, BufferedImage.TYPE_INT_RGB);
        int x = 10, y = 10;
        for (var e : all.entrySet()) {
            BufferedImage p = paint(e.getValue(), e.getKey());
            float unit = Math.min(0.006F, Math.min(1.25F / 186, 0.96F / (p.getHeight() / K - 8))), k = unit * 154 / K;
            int fw = Math.round(p.getWidth() * k), fh = Math.round(p.getHeight() * k);
            if (x + fw > 990) {
                x = 10;
                y += 180;
            }
            for (int j = 0; j < fh; j++) for (int i = 0; i < fw; i++) {
                long r = 0, g = 0, b = 0, n = 0;
                for (int v = (int) (j / k); v < Math.min(p.getHeight(), (j + 1) / k); v++) for (int u = (int) (i / k); u < Math.min(p.getWidth(), (i + 1) / k); u++) {
                    int c = p.getRGB(u, v);
                    r += c >> 16 & 255;
                    g += c >> 8 & 255;
                    b += c & 255;
                    n++;
                }
                if (y + j < 560) far.setRGB(x + i, y + j, (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
            }
            x += fw + 10;
        }
        ImageIO.write(far, "png", new File(FOLDER, "from-five-blocks.png"));
    }
}
