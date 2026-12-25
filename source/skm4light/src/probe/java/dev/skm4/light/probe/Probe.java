package dev.skm4.light.probe;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Plays a fixed list of commands and pictures in a new flat world, then closes the game. */
@Mod("skm4light_probe")
public final class Probe {
    private record Step(int after, Runnable run) {}

    private final Minecraft mc = Minecraft.getInstance();
    private final List<Step> steps = new ArrayList<>();
    private final String mode = System.getProperty("skm4light.probe", "look");
    /** Ticks before anything happens. A big pack needs many: its worlds load slowly and it shows things of its own first. */
    private final int calm = Integer.getInteger("skm4light.calm", 20);
    private int wait = 60, next, asked, patience = 200;
    private volatile int answered;
    private boolean drawn;
    private boolean started;
    private final List<Long> times = new ArrayList<>();
    private long last;
    private volatile long ticks, tickTime, tickStart;

    public Probe() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> {
            long now = System.nanoTime();
            times.add(now - last);
            last = now;
            drawn = true;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) -> tickStart = System.nanoTime());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> { tickTime += System.nanoTime() - tickStart; ticks++; });
        scene();
        // look, cost or both
        if (!mode.equals("cost")) look();
        if (!mode.equals("look")) cost();
        then(20, () -> {
            // with the whole pack, the game can hang while it closes
            Thread end = new Thread(() -> {
                try { Thread.sleep(8000); } catch (InterruptedException e) { return; }
                // which threads are still busy, and with what
                Thread.getAllStackTraces().forEach((t, stack) -> {
                    if (stack.length > 0) System.out.println("PROBE busy " + t.getName() + " " + t.getState() + "\n    " + java.util.Arrays.stream(stack).limit(25).map(Object::toString).collect(java.util.stream.Collectors.joining("\n    ")));
                });
                try { Thread.sleep(30000); } catch (InterruptedException e) { return; }
                System.out.println("PROBE still open after 38 s");
                Runtime.getRuntime().halt(0);
            });
            end.setDaemon(true);
            end.start();
            mc.stop();
        });
    }

    private void then(int after, Runnable run) { steps.add(new Step(after, run)); }

    private void run(String... commands) {
        MinecraftServer server = mc.getSingleplayerServer();
        asked++;
        server.execute(() -> {
            for (String c : commands) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
            answered++;
        });
    }

    private void shot(String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
    }

    private void look(String name, String at) { look(name, at, 14); }

    private void look(String name, String at, int after) {
        then(0, () -> {
            mc.player.getAbilities().flying = true;
            mc.player.onUpdateAbilities();
            mc.player.setDeltaMovement(0, 0, 0);
            run("tp Probe " + at);
        });
        then(after, () -> shot("look-" + name));
    }

    private void scene() {
        then(calm, () -> {
            mc.options.hideGui = true;
            mc.options.pauseOnLostFocus = false;
            run("gamerule doDaylightCycle false", "gamerule doMobSpawning false", "gamerule doWeatherCycle false", "gamerule sendCommandFeedback false",
                    "time set 18000", "gamemode creative Probe", "tp Probe 0 -50 0",
                    "fill -40 -61 -40 40 -61 40 stone", "fill -40 -60 -40 40 -40 40 air",
                    // a closed room with a window, 10 blocks north
                    "fill -4 -60 -16 4 -55 -8 stone_bricks hollow", "setblock 0 -58 -8 glass",
                    // a floor of slabs over a cellar, 20 blocks east
                    "fill 16 -60 -4 24 -51 4 stone_bricks hollow", "fill 17 -56 -3 23 -56 3 smooth_stone_slab[type=bottom]",
                    // free wall, chest, sign, machines, flowers
                    "fill -20 -60 -6 -20 -57 6 stone", "setblock -17 -60 -4 chest", "setblock -17 -60 -2 oak_sign", "setblock -17 -60 0 create:creative_motor[facing=north]",
                    "setblock -17 -60 -1 create:shaft[axis=z]", "setblock -17 -60 1 poppy", "setblock -16 -60 2 short_grass", "setblock -17 -60 3 oak_stairs", "setblock -17 -60 4 white_bed",
                    "summon pig -15 -60 -3 {NoAI:1b,Rotation:[90f,0f]}");
        });
        then(calm / 3 + 60, () -> {});
    }

    private static final String TORCH = "{NoGravity:1b,ShowArms:1b,Tags:[\"t\"],HandItems:[{id:\"minecraft:torch\",count:1},{}]}";

    private static String at(double x, double y, double z) { return "summon armor_stand " + x + " " + y + " " + z + " " + TORCH; }

    private void look() {
        String wall = "-20 -50 14 180 40", kill = "kill @e[tag=t]";
        look("01-wall-dark", wall, 20);
        then(0, () -> run(at(-18.5, -60, 0.5)));
        look("02-wall-ours", wall, 30);
        look("03-machines-ours", "-13 -59 0 90 15");
        then(0, () -> run(kill, "setblock -19 -60 0 torch"));
        look("04-wall-torch", wall, 40);
        look("05-machines-torch", "-13 -59 0 90 15");
        then(0, () -> run("setblock -19 -60 0 air", at(0.5, -59, -11.5)));
        look("06-room-ours", "10 -54 -1 135 20", 40);
        look("07-inside-ours", "-2.5 -59 -9.5 200 10");
        then(0, () -> run("setblock 0 -58 -8 stone_bricks"));
        look("08-room-shut-ours", "10 -54 -1 135 20", 30);
        then(0, () -> run("setblock 0 -58 -8 glass", kill, "setblock 0 -59 -12 torch"));
        look("09-room-torch", "10 -54 -1 135 20", 40);
        look("10-inside-torch", "-2.5 -59 -9.5 200 10");
        then(0, () -> run("setblock 0 -59 -12 air", at(20.5, -55.5, 0.5)));
        look("11-slab-below-ours", "18 -59 -2 -45 -25", 30);
        look("12-slab-above-ours", "18 -55 -2 -45 20");
        then(0, () -> run(kill, "setblock 20 -55 0 torch"));
        look("13-slab-below-torch", "18 -59 -2 -45 -25", 40);
        then(0, () -> run("setblock 20 -55 0 air", "item replace entity Probe weapon.mainhand with minecraft:torch"));
        look("14-hand", "-10 -59 6 150 10", 40);
        then(0, () -> run("item replace entity Probe weapon.mainhand with air", "summon tnt -10 -60 0 {fuse:400}", "summon item -13 -60 -3 {Item:{id:\"minecraft:glowstone\",count:1}}"));
        look("15-tnt-and-item", "-10 -56 9 160 25", 30);
        then(0, () -> run("kill @e[type=tnt]", "kill @e[type=item]"));
        look("16-wall-dark-again", wall, 40);
        // the own hand and body, first with a stick, then with a torch. The hand only shows together with the rest of the screen
        for (String item : new String[] {"stick", "torch"}) {
            then(0, () -> {
                mc.options.hideGui = false;
                run("item replace entity Probe weapon.mainhand with minecraft:" + item);
            });
            look("17-own-hand-" + item, "-30 -60 20 90 20", 40);
            then(0, () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            look("18-own-body-" + item, "-30 -60 20 90 20", 20);
            then(0, () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        }
        then(0, () -> {
            mc.options.hideGui = true;
            run("item replace entity Probe weapon.mainhand with air");
        });
    }

    /** 30 armour stands walk in circles. Their torches turn into sticks and back, so light on and off is measured in the same run. */
    private void cost() {
        then(0, () -> {
            mc.player.getAbilities().flying = true;
            mc.player.onUpdateAbilities();
            run("tp Probe 0 -45 34 180 35");
        });
        for (int i = 0; i < 30; i++) {
            int n = i;
            then(0, () -> run("summon armor_stand " + (n % 6 * 9 - 22) + ".5 -60 " + (n / 6 * 8 - 14) + ".5 " + TORCH.replace("NoGravity:1b", "NoGravity:1b,Marker:1b")));
        }
        String hold = "execute as @e[tag=t] run item replace entity @s weapon.mainhand with minecraft:";
        String walk = "setblock 0 -50 0 repeating_command_block{auto:1b,Command:\"execute as @e[tag=t] at @s run tp @s ^ ^ ^0.2 ~3 0\"}";
        for (int round = 1; round <= 3; round++) {
            then(0, () -> run("setblock 0 -50 0 air", hold + "stick"));
            measure("still, sticks");
            then(0, () -> run(hold + "torch"));
            measure("still, torches");
            then(0, () -> run(hold + "stick", walk));
            measure("walking, sticks");
            then(0, () -> run(hold + "torch"));
            measure("walking, torches");
        }
    }

    private void measure(String name) {
        then(30, () -> { times.clear(); last = System.nanoTime(); ticks = 0; tickTime = 0; });
        then(60, () -> {
            var sorted = new java.util.ArrayList<>(times);
            java.util.Collections.sort(sorted);
            double all = 0;
            for (long t : sorted) all += t;
            System.out.printf(java.util.Locale.ROOT, "PROBE %-18s frame %.2f ms, slowest 1%% %.2f ms, server tick %.2f ms, %s%n", name,
                    all / sorted.size() / 1e6, sorted.get(sorted.size() * 99 / 100) / 1e6, tickTime / 1e6 / Math.max(1, ticks),
                    dev.skm4.light.client.Lights.report());
            shot("cost-" + name.replace(", ", "-"));
        });
    }

    private void tick() {
        if (!started) {
            // other mods may show their own title screen
            if (mc.getOverlay() != null || mc.screen == null || wait-- > 0) return;
            started = true;
            wait = 0;
            String name = "probe" + System.currentTimeMillis();
            mc.createWorldOpenFlows().createFreshLevel(name,
                    new LevelSettings(name, GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1, false, false),
                    r -> r.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), mc.screen);
            return;
        }
        if (mc.player == null || mc.level == null) return;
        // first the loading screen, later whatever the pack wants to show to a new player
        if (mc.screen != null && next == 0 && patience-- > 0) return;
        if (mc.screen != null) mc.setScreen(null);
        // a slow server or a frozen picture must not eat up the waiting time
        if (answered != asked || !drawn) return;
        drawn = false;
        while (next < steps.size()) {
            Step s = steps.get(next);
            if (wait < s.after) { wait++; return; }
            wait = 0;
            next++;
            s.run.run();
        }
    }
}
