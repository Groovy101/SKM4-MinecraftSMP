package dev.skm4.introdev;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.skm4.intro.client.Intro;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Test tool, driven by the file "crew.txt" in the game folder. It is read line by line and removed; "crew.log" says what happened.
 *   world SEED          leaves the current world and makes a new one (deletes the old test world of that name)
 *   play                starts the film the way /intro does and lets it run, once the card has got its click (click 0.5 0.5)
 *   at T NAME           holds the film at second T and saves shots/NAME.png
 *   range A B FPS NAME  saves shots/NAME_0001.png and so on
 *   run COMMAND         runs a server command
 *   view N              render distance
 *   press / release     left mouse button on the open screen;  click X Y: click at that part (0 to 1) of the screen
 *   listen SECONDS NAME  writes what the film's music plays to shots/NAME.pcm (16 bits, two channels, 44100), once a film has started
 *   record FPS FFMPEG   films all that is on the screen, as fast as it really is, to shots/reel.mkv; shots/reel.txt says for every picture how far the film was. cut ends it
 *   until SECONDS       waits until the film has ended, at most so long
 *   pan SECONDS DEGREES the player slowly looks around
 *   slot N              what the player holds, 0 to 8
 *   wait SECONDS, shot NAME (whatever is on the screen), free (lets go of the clock), leave, quit
 */
@Mod(value = "skm4introdev", dist = Dist.CLIENT)
public final class Crew {
    private static final Logger LOG = LogUtils.getLogger();
    private final Deque<String> todo = new ArrayDeque<>();
    private double wait;
    private String save;
    private int settle;
    private boolean seen;

    public Crew() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> { if (!busy()) tick(); });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> { picture(); if (reel != null) reel.picture(); });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> look());
    }

    private Reel reel;
    private double panFor, panStart;
    private float panBy, panFrom;

    private void look() {
        var p = Minecraft.getInstance().player;
        if (panFor <= 0 || p == null) return;
        double k = Math.min(1, (now() - panStart) / panFor);
        float yaw = panFrom + panBy * (float) (k * k * (3 - 2 * k));
        p.setYRot(yaw);
        p.yRotO = yaw;
        if (k >= 1) panFor = 0;
    }

    /** Pictures of the window at an even pace. Where the game is slower, a picture stays for longer. */
    private static final class Reel {
        private record Picture(byte[] all, long times) {}
        private final java.util.concurrent.BlockingQueue<Picture> full = new java.util.concurrent.LinkedBlockingQueue<>();
        private final java.util.concurrent.BlockingQueue<byte[]> empty = new java.util.concurrent.LinkedBlockingQueue<>();
        private static final Picture END = new Picture(null, 0);
        private final int fps, width, height;
        private final java.nio.ByteBuffer pixels;
        private final java.io.PrintWriter list;
        private final Thread writer;
        private final double start = now();
        private long done, real;

        Reel(int fps, String ffmpeg) throws IOException {
            this.fps = fps;
            RenderTarget t = Minecraft.getInstance().getMainRenderTarget();
            width = t.width;
            height = t.height;
            pixels = org.lwjgl.system.MemoryUtil.memAlloc(width * height * 4);
            Path shots = dir().resolve("shots");
            Files.createDirectories(shots);
            list = new java.io.PrintWriter(shots.resolve("reel.txt").toFile());
            Process p = new ProcessBuilder(ffmpeg, "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", width + "x" + height, "-r", "" + fps, "-i", "-", "-vf", "vflip,crop=trunc(iw/2)*2:trunc(ih/2)*2", "-c:v", "h264_amf", "-quality", "speed", "-rc", "cqp", "-qp_i", "16", "-qp_p", "18", "-pix_fmt", "yuv420p", shots.resolve("reel.mkv").toString())
                    .redirectErrorStream(true).redirectOutput(shots.resolve("reel.log").toFile()).start();
            writer = new Thread(() -> {
                try (var out = p.getOutputStream()) {
                    for (Picture p1; (p1 = full.take()) != END; ) { for (long i = 0; i < p1.times; i++) out.write(p1.all); if (empty.size() < 8) empty.add(p1.all); }
                } catch (IOException | InterruptedException e) { LOG.error("[crew] reel", e); }
                try { p.waitFor(); } catch (InterruptedException ignored) { }
            }, "reel");
            writer.start();
            say("reel " + width + "x" + height + " at " + fps);
        }

        void picture() {
            RenderTarget t = Minecraft.getInstance().getMainRenderTarget();
            long due = (long) ((now() - start) * fps) + 1 - done;
            if (due <= 0 || t.width != width || t.height != height) return;
            t.bindRead();
            org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
            pixels.clear();
            org.lwjgl.opengl.GL11.glReadPixels(0, 0, width, height, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, pixels);
            t.unbindRead();
            real++;
            byte[] b = empty.poll();
            if (b == null) b = new byte[width * height * 4];
            pixels.get(0, b);
            full.add(new Picture(b, due));
            for (long i = 0; i < due; i++) {
                list.println(done++ + " " + (Intro.playing() ? Intro.time() : Float.NaN) + " " + (i > 0 ? "again" : "new") + " " + Minecraft.getInstance().getFps());
            }
        }

        void cut() {
            full.add(END);
            list.close();
            try { writer.join(60000); } catch (InterruptedException ignored) { }
            org.lwjgl.system.MemoryUtil.memFree(pixels);
            say("reel: " + done + " pictures, " + real + " of them new");
        }
    }

    private static double now() { return System.nanoTime() / 1.0e9; }

    private boolean busy() { return save != null || now() < wait; }

    private static Path dir() { return Minecraft.getInstance().gameDirectory.toPath(); }

    private float before = -1;

    private static void say(String s) {
        LOG.info("[crew] {}", s);
        try { Files.writeString(dir().resolve("crew.log"), s + "\n", java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND); } catch (IOException ignored) { }
    }

    private void picture() {
        if (save == null || settle-- > 0) return;
        RenderTarget t = Minecraft.getInstance().getMainRenderTarget();
        try (NativeImage i = Screenshot.takeScreenshot(t)) {
            File f = dir().resolve("shots").resolve(save + ".png").toFile();
            f.getParentFile().mkdirs();
            i.writeToFile(f);
        } catch (IOException e) {
            say("could not save " + save + ": " + e);
        }
        save = null;
        if (todo.isEmpty()) say("done"); else if (todo.peek().startsWith("at ") || todo.peek().startsWith("shot ")) next();
    }

    private void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (todo.isEmpty()) {
            Path f = dir().resolve("crew.txt");
            if (!Files.exists(f)) return;
            try {
                for (String s : Files.readAllLines(f)) if (!s.isBlank() && !s.startsWith("#")) todo.add(s.strip());
                Files.delete(f);
            } catch (IOException e) { return; }
            if (todo.isEmpty()) return;
        }
        if (mc.getOverlay() != null || mc.screen == null && mc.level == null) return;
        next();
    }

    private static void listen(Minecraft mc, int seconds, String name) throws Exception {
        var make = Class.forName("dev.skm4.intro.client.Score$Music").getDeclaredConstructor();
        make.setAccessible(true);
        var music = (net.minecraft.client.resources.sounds.SoundInstance) make.newInstance();
        music.resolve(mc.getSoundManager());
        var stream = music.getStream(new net.minecraft.client.sounds.SoundBufferLibrary(mc.getResourceManager()), music.getSound(), false).get();
        var out = new java.io.File(mc.gameDirectory, "shots/" + name + ".pcm");
        out.getParentFile().mkdirs();
        try (stream; var to = new java.io.FileOutputStream(out)) {
            for (long n = 0; n < seconds * 44100L * 4; ) {
                var b = stream.read(65536);
                if (!b.hasRemaining()) break;
                byte[] all = new byte[b.remaining()];
                b.get(all);
                to.write(all);
                n += all.length;
            }
        }
    }

    private void next() {
        Minecraft mc = Minecraft.getInstance();
        String line = todo.poll();
        if (line == null) return;
        String[] a = line.split(" ", 3);
        try {
            switch (a[0]) {
                case "world" -> world(mc, Long.parseLong(a[1]));
                case "play" -> { Intro.held = Float.NaN; Intro.offered(true, true); }
                case "at" -> {
                    if (!Intro.playing()) { Intro.held = Float.NaN; Intro.offered(true, true); todo.addFirst(line); wait = now() + 0.3; return; }
                    if (Intro.time() < 0 && Float.isNaN(Intro.held)) { Intro.begin(); todo.addFirst(line); wait = now() + 0.2; return; }
                    Intro.held = Float.parseFloat(a[1]);
                    save = a[2];
                    // One picture after the other needs no time to settle, a jump does.
                    settle = Math.abs(Intro.held - before) < 0.2F ? 0 : 2;
                    before = Intro.held;
                }
                case "range" -> {
                    String[] b = line.split(" ");
                    float from = Float.parseFloat(b[1]), to = Float.parseFloat(b[2]), fps = Float.parseFloat(b[3]);
                    Deque<String> more = new ArrayDeque<>();
                    int n = 0;
                    for (float t = from; t < to; t = from + ++n / fps) more.add(String.format(java.util.Locale.ROOT, "at %.4f %s_%04d", t, b[4], n + 1));
                    while (!more.isEmpty()) todo.addFirst(more.pollLast());
                }
                case "run" -> mc.player.connection.sendCommand(line.substring(4));
                case "view" -> mc.options.renderDistance().set(Integer.parseInt(a[1]));
                case "press" -> mc.screen.mouseClicked(1, 1, 0);
                case "release" -> mc.screen.mouseReleased(1, 1, 0);
                case "click" -> mc.screen.mouseClicked(Float.parseFloat(a[1]) * mc.screen.width, Float.parseFloat(a[2]) * mc.screen.height, 0);
                case "join" -> {
                    if (mc.level != null) leave(mc);
                    var to = net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(a[1]);
                    net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.screen, mc, to, new net.minecraft.client.multiplayer.ServerData("crew", a[1], net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
                    wait = now() + 3;
                }
                case "say" -> say(line.substring(4) + ": " + mc.getFps() + " pictures a second, health " + mc.player.getHealth() + ", at " + mc.player.blockPosition().toShortString() + ", film " + Intro.playing() + " " + Intro.time());
                case "listen" -> { try { listen(mc, Integer.parseInt(a[1]), a[2]); } catch (Exception e) { throw new IllegalStateException(e); } }
                case "biome" -> biome(mc, a[1]);
                case "record" -> { try { reel = new Reel(Integer.parseInt(a[1]), a[2]); } catch (IOException e) { say("cannot record: " + e); } }
                case "pan" -> { panFor = Double.parseDouble(a[1]); panBy = Float.parseFloat(a[2]); panStart = now(); panFrom = mc.player.getYRot(); wait = now() + panFor; }
                case "slot" -> mc.player.getInventory().selected = Integer.parseInt(a[1]);
                case "cut" -> { reel.cut(); reel = null; }
                case "until" -> {
                    double left = Double.parseDouble(a[1]) - 0.25;
                    if (left > 0 && (!seen || Intro.playing())) { seen |= Intro.playing(); todo.addFirst("until " + left); wait = now() + 0.25; } else { say("the film was " + (seen ? "there" : "not there") + ", " + left + " seconds left"); seen = false; }
                }
                case "wait" -> wait = now() + Double.parseDouble(a[1]);
                case "shot" -> { save = a[1]; settle = 1; }
                case "free" -> Intro.held = Float.NaN;
                case "leave" -> leave(mc);
                case "quit" -> { if (mc.level != null) leave(mc); mc.stop(); }
                default -> say("unknown: " + line);
            }
            if (!a[0].equals("at")) say("ok " + line + (Intro.playing() ? " | film " + Intro.time() : " | screen " + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName())));
        } catch (RuntimeException e) {
            LOG.error("[crew] {}", line, e);
            say("failed " + line + ": " + e);
        }
    }

    /** Moves the player and the world spawn to the nearest biome of this kind. */
    private void biome(Minecraft mc, String id) {
        var server = mc.getSingleplayerServer();
        var name = mc.player.getUUID();
        server.execute(() -> {
            var l = server.overworld();
            var p = server.getPlayerList().getPlayer(name);
            var found = l.findClosestBiome3d(b -> b.is(net.minecraft.resources.ResourceLocation.parse(id)), p.blockPosition(), 6400, 32, 64);
            if (found == null) { say("no " + id + " here"); return; }
            // A few steps into it, so it is not only its edge.
            int x = found.getFirst().getX(), z = found.getFirst().getZ();
            x += (int) (Math.signum(x - p.getX()) * 48); z += (int) (Math.signum(z - p.getZ()) * 48);
            l.getChunk(x >> 4, z >> 4);
            int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            p.teleportTo(l, x + 0.5, y, z + 0.5, 0, 0);
            l.setDefaultSpawnPos(new net.minecraft.core.BlockPos(x, y, z), 0);
            say(id + " at " + x + " " + y + " " + z);
        });
        wait = now() + 8;
    }

    private static void leave(Minecraft mc) {
        Intro.held = Float.NaN;
        if (mc.level != null) { mc.level.disconnect(); mc.disconnect(); }
        mc.setScreen(new TitleScreen());
    }

    private void world(Minecraft mc, long seed) {
        if (mc.level != null) leave(mc);
        String name = "crew" + seed;
        try {
            Path p = mc.getLevelSource().getBaseDir().resolve(name);
            if (Files.exists(p)) net.neoforged.neoforge.common.util.Lazy.of(() -> { try { org.apache.commons.io.FileUtils.deleteDirectory(p.toFile()); } catch (IOException ignored) { } return 0; }).get();
        } catch (RuntimeException ignored) { }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings s = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(name, s, new WorldOptions(seed, true, false),
                r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(), mc.screen);
        wait = now() + 3;
    }
}
