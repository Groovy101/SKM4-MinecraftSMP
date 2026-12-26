package dev.skm4.quickprobe;

import java.io.File;
import java.util.List;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Test runs only.
 * -Dskm4quick.dump=file      writes a line per model
 * -Dskm4quick.reloads=n      reloads the resources n times at the title screen
 * -Dskm4quick.shots=prefix;x y z yaw pitch;...   in a world: goes to each place, takes a picture, reloads once, takes them all again, and stops the game
 */
@Mod(value = "skm4quickprobe", dist = Dist.CLIENT)
public final class Probe {
    static final Logger LOG = LogUtils.getLogger();
    private int reloads = Integer.getInteger("skm4quick.reloads", 0), wait = 60, step = 0, round = 0;
    private final String[] shots = System.getProperty("skm4quick.shots", "").split(";");
    private boolean reloading, reloaded;
    private long started;

    public Probe(IEventBus bus) {
        String dump = System.getProperty("skm4quick.dump");
        if (dump != null) bus.addListener(EventPriority.LOWEST, (ModelEvent.BakingCompleted e) -> ModelDump.write(dump, e.getModels()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
    }

    private void reload(Minecraft mc) {
        reloading = true;
        started = System.nanoTime();
        mc.reloadResourcePacks().thenRun(() -> {
            LOG.info("PROBE reload done in {} s", (System.nanoTime() - started) / 1_000_000_000.0);
            reloading = false;
            reloaded = reloads == 0;
        });
    }

    private void tick(Minecraft mc) {
        if (reloading || mc.getOverlay() != null) return;
        if (reloads > 0 && mc.level == null && mc.screen instanceof TitleScreen) {
            if (--wait > 0) return;
            wait = 40;
            reloads--;
            reload(mc);
            if (reloads == 0) LOG.info("PROBE last reload started");
            return;
        }
        if (reloaded && shots.length < 2) { LOG.info("PROBE finished, stopping"); mc.stop(); return; }
        if (shots.length > 1 && mc.level == null && (mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen || mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen)) {
            LOG.info("PROBE question: {}", mc.screen.getTitle().getString());
            for (var c : List.copyOf(mc.screen.children())) if (c instanceof net.minecraft.client.gui.components.Button b) { b.onPress(); break; }
            return;
        }
        if (shots.length < 2 || mc.level == null || mc.player == null) return;
        if (mc.screen != null) mc.setScreen(null);
        mc.options.hideGui = true;
        if (--wait > 0) return;
        if (step == 0 && round == 0) for (String c : List.of("gamemode spectator", "time set 6000", "weather clear", "gamerule doDaylightCycle false", "tick freeze")) mc.player.connection.sendCommand(c);
        int place = step / 2 + 1;
        if (place < shots.length) {
            if (step % 2 == 0) {
                mc.player.connection.sendCommand("tp @s " + shots[place]);
                wait = 240; // 12 s for the chunks
            } else {
                Screenshot.grab(new File(shots[0]), "place" + place + "-round" + round + ".png", mc.getMainRenderTarget(), m -> LOG.info("PROBE {}", m.getString()));
                wait = 10;
            }
            step++;
        } else if (round == 0) {
            round = 1;
            step = 0;
            wait = 100;
            reload(mc);
        } else {
            LOG.info("PROBE finished, stopping");
            mc.stop();
        }
    }
}
