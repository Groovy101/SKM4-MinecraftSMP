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
 *   play                starts the film the way /intro does and lets it run
 *   at T NAME           holds the film at second T and saves shots/NAME.png
 *   range A B FPS NAME  saves shots/NAME_0001.png and so on
 *   run COMMAND         runs a server command
 *   view N              render distance
 *   press / release     left mouse button on the open screen;  click X Y: click at that part (0 to 1) of the screen
 *   wait SECONDS, shot NAME (whatever is on the screen), free (lets go of the clock), leave, quit
 */
@Mod(value = "skm4introdev", dist = Dist.CLIENT)
public final class Crew {
    private static final Logger LOG = LogUtils.getLogger();
    private final Deque<String> todo = new ArrayDeque<>();
    private double wait;
    private String save;
    private int settle;

    public Crew() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> { if (!busy()) tick(); });
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> picture());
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
                    if (Intro.time() < 0 && Float.isNaN(Intro.held)) { todo.addFirst(line); wait = now() + 0.2; return; }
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
                case "say" -> say(line.substring(4) + ": health " + mc.player.getHealth() + ", at " + mc.player.blockPosition().toShortString() + ", film " + Intro.playing() + " " + Intro.time());
                case "biome" -> biome(mc, a[1]);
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
