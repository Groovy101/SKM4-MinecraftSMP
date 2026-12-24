package dev.skm4.core.devtest;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;

/**
 * Test only, never in the pack. Drives a dev client from run/<client>/puppet.txt (append lines; each is read once) so the
 * features can be filmed without a person at the keyboard. Input goes through Minecraft's own keyboard and mouse handlers,
 * so the mod sees it exactly like real input.
 *
 * <pre>
 * wait 20            ticks
 * look Friend 12     turn to that player's face over 12 ticks
 * lookat x y z 12    turn to a point
 * turn yaw pitch 12
 * key 88             press and release a GLFW key (88 = X)
 * hold 340 / release 340
 * scroll 1           one wheel notch (negative: down)
 * click              left click;  rclick: right click
 * mouse gx gy        move the cursor to GUI coordinates (for screens)
 * type text          type characters into the focused box
 * cmd say hi         run a command as this player (no slash)
 * mark name          writes "name millis" to puppet-marks.txt
 * </pre>
 */
@EventBusSubscriber(modid = "skm4core", value = Dist.CLIENT)
public final class DevPuppet {
    private DevPuppet() {}

    private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
    private static long readLines;
    private static int wait;
    private static int turnTicks;
    private static float fromYaw, fromPitch, toYaw, toPitch;
    private static int turnTotal;
    private static int releaseKey = -1;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        read(mc);
        if (turnTicks > 0) {
            turnTicks--;
            float t = 1 - turnTicks / (float) turnTotal;
            t = t * t * (3 - 2 * t);
            mc.player.setYRot(fromYaw + (toYaw - fromYaw) * t);
            mc.player.setXRot(fromPitch + (toPitch - fromPitch) * t);
            mc.player.yRotO = mc.player.getYRot();
            mc.player.xRotO = mc.player.getXRot();
        }
        if (releaseKey >= 0) {
            key(mc, releaseKey, GLFW.GLFW_RELEASE);
            releaseKey = -1;
        }
        if (wait > 0) { wait--; return; }
        while (!QUEUE.isEmpty() && wait == 0) {
            String line = QUEUE.poll().trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            try {
                run(mc, line);
            } catch (Exception ex) {
                System.out.println("[puppet] failed: " + line + " " + ex);
            }
            if (releaseKey >= 0) break;
        }
    }

    private static void read(Minecraft mc) {
        Path f = mc.gameDirectory.toPath().resolve("puppet.txt");
        try {
            if (!Files.exists(f)) return;
            List<String> all = Files.readAllLines(f, StandardCharsets.UTF_8);
            if (all.size() < readLines) readLines = 0; // file was reset
            for (long i = readLines; i < all.size(); i++) QUEUE.add(all.get((int) i));
            readLines = all.size();
        } catch (Exception ignored) {}
    }

    private static void run(Minecraft mc, String line) throws Exception {
        String[] a = line.split(" ");
        long win = mc.getWindow().getWindow();
        switch (a[0]) {
            case "wait" -> wait = Integer.parseInt(a[1]);
            case "look" -> {
                for (Player p : mc.level.players()) if (p.getGameProfile().getName().equals(a[1])) turnTo(mc, p.getEyePosition(), a.length > 2 ? Integer.parseInt(a[2]) : 10);
            }
            case "lookent" -> {
                // nearest non-player entity of that type id path, e.g. guard
                Entity best = null;
                for (Entity en : mc.level.entitiesForRendering()) {
                    if (en == mc.player || !en.getType().toString().contains(a[1])) continue;
                    if (best == null || en.distanceTo(mc.player) < best.distanceTo(mc.player)) best = en;
                }
                if (best != null) turnTo(mc, best.getEyePosition(), a.length > 2 ? Integer.parseInt(a[2]) : 10);
            }
            case "lookat" -> turnTo(mc, new Vec3(Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3])), a.length > 4 ? Integer.parseInt(a[4]) : 10);
            case "turn" -> {
                fromYaw = mc.player.getYRot();
                fromPitch = mc.player.getXRot();
                toYaw = Float.parseFloat(a[1]);
                toPitch = Float.parseFloat(a[2]);
                turnTotal = turnTicks = a.length > 3 ? Integer.parseInt(a[3]) : 10;
                wait = turnTicks;
            }
            case "key" -> {
                key(mc, Integer.parseInt(a[1]), GLFW.GLFW_PRESS);
                releaseKey = Integer.parseInt(a[1]);
            }
            case "hold" -> key(mc, Integer.parseInt(a[1]), GLFW.GLFW_PRESS);
            case "release" -> key(mc, Integer.parseInt(a[1]), GLFW.GLFW_RELEASE);
            case "scroll" -> {
                grab(mc);
                call(mc.mouseHandler, "onScroll", new Class[]{long.class, double.class, double.class}, win, 0.0, Double.parseDouble(a[1]));
            }
            case "click", "rclick" -> {
                grab(mc);
                int b = a[0].equals("click") ? 0 : 1;
                call(mc.mouseHandler, "onPress", new Class[]{long.class, int.class, int.class, int.class}, win, b, GLFW.GLFW_PRESS, 0);
                call(mc.mouseHandler, "onPress", new Class[]{long.class, int.class, int.class, int.class}, win, b, GLFW.GLFW_RELEASE, 0);
            }
            case "mouse" -> {
                double s = mc.getWindow().getGuiScale();
                call(mc.mouseHandler, "onMove", new Class[]{long.class, double.class, double.class}, win, Double.parseDouble(a[1]) * s, Double.parseDouble(a[2]) * s);
            }
            case "guiclick" -> {
                double s = mc.getWindow().getGuiScale();
                call(mc.mouseHandler, "onMove", new Class[]{long.class, double.class, double.class}, win, Double.parseDouble(a[1]) * s, Double.parseDouble(a[2]) * s);
                call(mc.mouseHandler, "onPress", new Class[]{long.class, int.class, int.class, int.class}, win, 0, GLFW.GLFW_PRESS, 0);
                call(mc.mouseHandler, "onPress", new Class[]{long.class, int.class, int.class, int.class}, win, 0, GLFW.GLFW_RELEASE, 0);
            }
            case "type" -> {
                String text = line.substring(5);
                for (int i = 0; i < text.length(); i++) call(mc.keyboardHandler, "charTyped", new Class[]{long.class, int.class, int.class}, win, (int) text.charAt(i), 0);
            }
            case "cmd" -> mc.player.connection.sendCommand(line.substring(4));
            case "mark" -> Files.writeString(mc.gameDirectory.toPath().resolve("puppet-marks.txt"), a[1] + " " + System.currentTimeMillis() + "\n",
                    StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            case "gui" -> mc.options.hideGui = a[1].equals("off");
            case "f5" -> mc.options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(a[1])]);
            default -> System.out.println("[puppet] unknown: " + line);
        }
    }

    private static void turnTo(Minecraft mc, Vec3 at, int ticks) {
        Vec3 d = at.subtract(mc.player.getEyePosition());
        fromYaw = mc.player.getYRot();
        fromPitch = mc.player.getXRot();
        float yaw = (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90);
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        // the short way round
        while (yaw - fromYaw > 180) yaw -= 360;
        while (yaw - fromYaw < -180) yaw += 360;
        toYaw = yaw;
        toPitch = pitch;
        turnTotal = turnTicks = Math.max(1, ticks);
        wait = turnTicks;
    }

    private static void key(Minecraft mc, int key, int action) {
        int sc = GLFW.glfwGetKeyScancode(key);
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, sc, action, 0);
    }

    /** In-game clicks only attack when the mouse is grabbed, and an unfocused window never grabs it. */
    private static void grab(Minecraft mc) throws Exception {
        if (mc.screen != null) return;
        Field f = mc.mouseHandler.getClass().getDeclaredField("mouseGrabbed");
        f.setAccessible(true);
        f.setBoolean(mc.mouseHandler, true);
    }

    private static void call(Object o, String name, Class<?>[] types, Object... args) throws Exception {
        Method m = o.getClass().getDeclaredMethod(name, types);
        m.setAccessible(true);
        m.invoke(o, args);
    }
}
