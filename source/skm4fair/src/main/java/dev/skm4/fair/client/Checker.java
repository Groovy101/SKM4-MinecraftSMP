package dev.skm4.fair.client;

import com.google.gson.GsonBuilder;
import dev.skm4.fair.FairNet;
import dev.skm4.fair.Findings;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The player's side. Answers when the server asks, and reports again by itself when packs, shaders or the way blocks are drawn
 * change. What was sent last is always in logs/skm4fair-report.json, for the player to read.
 */
@Mod(value = SKM4Fair.MODID, dist = Dist.CLIENT)
public final class Checker {
    /** One slow thread: hashing 700 MB of mods must not be felt in the game. */
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().name("skm4fair-check").daemon().priority(Thread.MIN_PRIORITY).factory());
    private static final Random RANDOM = new Random();
    /** For the full look in each tick, in nanoseconds. Even a slow computer is done long before the server stops waiting. */
    private static final long PER_TICK = 3_000_000;

    /** From the server's last question; 0 while not on a server that asks. */
    private static long nonce;
    /** Ticks until the full look at blocks, -1 = not planned. */
    private static int fullIn = -1;
    private static int quickIn = -1;
    private static Findings.Look look = new Findings.Look();
    /** The full look that is going on, or the last one, which can answer again. */
    private static FullLook full;
    /** Counts everything that can change what a full look finds. */
    private static int changes;
    /** Only to notice another world. */
    private static ClientLevel level;
    private static String mark = "";
    private static String shader = "";
    /** Models were bad once; look again before saying so, in case they were only half loaded. */
    private static boolean secondLook;

    public Checker(IEventBus modBus) {
        modBus.addListener((FMLLoadCompleteEvent e) -> WORK.execute(Checker::warmUp));
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) rm -> {
            forget();
            plan(5);
        }));
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            forget();
            plan(60);
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            nonce = 0;
            fullIn = quickIn = -1;
            forget();
            level = null;
        });
        bus.addListener((TagsUpdatedEvent e) -> {
            if (e.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
                forget();
                plan(40);
            }
        });
        bus.addListener((ClientTickEvent.Post e) -> tick());
    }

    /** Mods are hashed right after the start, so the answer is ready when the player joins. */
    private static void warmUp() {
        try {
            Inventory.mods();
        } catch (RuntimeException | LinkageError e) {
            SKM4Fair.LOG.warn("[SKM4 fair play] Could not list the mods", e);
        }
    }

    public static void asked(long number) {
        nonce = number;
        plan(20);
    }

    /** All chunks are being drawn anew. That is what an x-ray mod has to do when it is switched on. */
    public static void chunksRedrawn() {
        quickIn = 2;
        changes++;
    }

    /** Whatever was found is out of date, and what is going on would mix old and new. */
    private static void forget() {
        changes++;
        full = null;
    }

    private static void plan(int ticks) {
        fullIn = Math.max(fullIn, ticks);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (nonce == 0 || mc.level == null || mc.player == null || mc.getOverlay() != null) {
            return;
        }
        if (level != mc.level) {
            level = mc.level;
            changes++;
        }
        if (fullIn >= 0 && fullIn-- == 0) {
            begin();
        } else if (fullIn < 0 && quickIn >= 0 && quickIn-- == 0) {
            quickIn = 100 + RANDOM.nextInt(100);
            Findings.Look q = LookProbe.quick();
            if (!q.mark.equals(mark) && (q.drawn.size() >= 3 || q.hollow)) {
                fullIn = -1;
                beginNew();
                full.workAtOnce(); // Right now: whoever taps the key has it switched off again in a second.
                finish();
            } else if (!q.mark.equals(mark) || !shader.equals(shaderName())) {
                plan(1);
            }
        }
        if (full != null && !full.done() && full.work(PER_TICK)) {
            finish();
        }
    }

    /** Answers from the last full look if nothing has changed since, with a new quick one. */
    private static void begin() {
        if (!shader.equals(shaderName())) {
            changes++;
        }
        if (full != null && full.changes == changes) {
            Findings.Look q = LookProbe.quick();
            if (full.fits(q, changes)) {
                full.refresh(q);
                compareWith(q);
                if (full.done()) {
                    SKM4Fair.LOG.debug("[SKM4 fair play] Nothing has changed since the last full look, it answers again");
                    finish();
                }
                return;
            }
        }
        beginNew();
    }

    private static void beginNew() {
        full = LookProbe.begin(changes, WORK);
        compareWith(full.result());
    }

    /** What the quick looks from now on are compared with. */
    private static void compareWith(Findings.Look l) {
        mark = l.mark;
        shader = shaderName();
        quickIn = 100;
    }

    private static void finish() {
        Findings.Look l = full.result();
        if (LookProbe.unsure(l) && !secondLook) {
            secondLook = true;
            full = null;
            plan(20);
            return;
        }
        secondLook = false;
        look = l;
        send();
    }

    /** Collects the rest on the slow thread and sends it from the game's. */
    private static void send() {
        Minecraft mc = Minecraft.getInstance();
        long number = nonce;
        Findings f = new Findings();
        f.look = look;
        List<Pack> packs = List.copyOf(mc.getResourcePackRepository().getSelectedPacks());
        Path folder = mc.getResourcePackDirectory();
        String shaderNow = shader;
        WORK.execute(() -> {
            part(f, "mods", () -> f.items.addAll(Inventory.mods()));
            part(f, "Java add-ons", () -> f.items.addAll(Inventory.agents()));
            for (Pack p : packs) {
                // Other packs come from inside mods, which are in the list already.
                if (p.getId().startsWith("file/")) {
                    part(f, "resource packs", () -> {
                        Findings.Item i = Inventory.item("pack", folder.resolve(p.getId().substring(5)));
                        i.info = p.getTitle().getString();
                        f.items.add(i);
                    });
                }
            }
            if (!shaderNow.isEmpty()) {
                part(f, "shaders", () -> f.items.add(Inventory.item("shader", mc.gameDirectory.toPath().resolve("shaderpacks").resolve(shaderNow))));
            }
            part(f, "settings", () -> {
                f.settings.addAll(Inventory.settings());
                f.settings.addAll(Inventory.javaOptions());
            });
            try {
                byte[] data = FairNet.pack(f);
                note(f);
                mc.execute(() -> {
                    if (nonce == number && mc.getConnection() != null) {
                        PacketDistributor.sendToServer(new FairNet.Report(number, data));
                    }
                });
            } catch (RuntimeException | LinkageError e) {
                SKM4Fair.LOG.warn("[SKM4 fair play] The check failed", e);
            }
        });
    }

    /** One part that breaks must not keep the rest from being sent. */
    private static void part(Findings f, String name, Runnable run) {
        try {
            run.run();
        } catch (RuntimeException | LinkageError e) {
            f.look.failed.add(name);
            SKM4Fair.LOG.warn("[SKM4 fair play] Could not check: {}", name, e);
        }
    }

    private static void note(Findings f) {
        try {
            Path file = SKM4Fair.gameDir().resolve("logs").resolve("skm4fair-report.json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(f));
        } catch (IOException e) {
            SKM4Fair.LOG.debug("[SKM4 fair play] Could not write the report file", e);
        }
    }

    /** File name of the shader pack in use, empty without one. */
    private static String shaderName() {
        if (!ModList.get().isLoaded("iris")) {
            return "";
        }
        try {
            return IrisLook.pack();
        } catch (RuntimeException | LinkageError e) {
            return "";
        }
    }

    /** Only loaded when Iris is there. */
    private static final class IrisLook {
        static String pack() {
            String name = net.irisshaders.iris.Iris.getCurrentPackName();
            return name == null || name.startsWith("(") || !net.irisshaders.iris.Iris.isPackInUseQuick() ? "" : name;
        }
    }
}
