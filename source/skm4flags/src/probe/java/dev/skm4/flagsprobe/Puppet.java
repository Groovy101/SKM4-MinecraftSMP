package dev.skm4.flagsprobe;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.file.*;
import java.util.*;

/** Reads new lines of puppet.txt in the game folder and does what they say, one a tick. */
@Mod(value = "skm4flagsprobe", dist = Dist.CLIENT)
public final class Puppet {
    private final Path file = Path.of("puppet.txt");
    private final Deque<String> todo = new ArrayDeque<>();
    private int read, wait;
    private long from, frames, worst, last;
    private List<Long> times;
    private double seconds;

    public Puppet() {
        try { Files.writeString(file, ""); } catch (Exception e) { throw new RuntimeException(e); }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> frame());
        NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent e) -> say("chat " + e.getMessage().getString()));
    }
    private static void say(String s) { System.out.println("PUPPET " + s); }

    private void frame() {
        if (times == null) return;
        long n = System.nanoTime();
        if (last != 0) times.add(n - last);
        last = n;
        if (n - from > seconds * 1e9) {
            Collections.sort(times);
            double sum = times.stream().mapToLong(x -> x).sum();
            say(String.format(Locale.ROOT, "fps %.1f, mean %.2f ms, median %.2f ms, 99%% %.2f ms, frames %d", times.size() / sum * 1e9, sum / times.size() / 1e6, times.get(times.size() / 2) / 1e6, times.get(times.size() * 99 / 100) / 1e6, times.size()));
            times = null;
        }
    }

    private void tick() {
        try {
            List<String> l = Files.readAllLines(file);
            if (l.size() < read) read = 0;
            while (read < l.size()) { String s = l.get(read++).strip(); if (!s.isEmpty()) todo.add(s); }
        } catch (Exception e) { return; }
        if (wait > 0) { wait--; return; }
        if (times != null || todo.isEmpty()) return;
        String s = todo.poll();
        try { run(s); } catch (Throwable t) { say("FAILED " + s + ": " + t); t.printStackTrace(); }
    }

    private static void click(KeyMapping k) { KeyMapping.click(k.getKey()); }
    private static void hold(KeyMapping k, String v) { KeyMapping.set(k.getKey(), v.equals("on")); }

    private void run(String s) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        String[] a = s.split("\\s+");
        String rest = s.contains(" ") ? s.substring(s.indexOf(' ') + 1) : "";
        switch (a[0]) {
            case "cmd" -> mc.player.connection.sendCommand(rest);
            // srv <command>: as the console of the built-in server
            case "srv" -> { var v = mc.getSingleplayerServer(); v.execute(() -> v.getCommands().performPrefixedCommand(v.createCommandSourceStack(), rest)); }
            case "wait" -> wait = Integer.parseInt(a[1]);
            case "look" -> { mc.player.setYRot(Float.parseFloat(a[1])); mc.player.setXRot(Float.parseFloat(a[2])); mc.player.yRotO = mc.player.getYRot(); mc.player.xRotO = mc.player.getXRot(); }
            case "use" -> click(mc.options.keyUse);
            case "attack" -> click(mc.options.keyAttack);
            case "pick" -> click(mc.options.keyPickItem);
            case "sneak" -> hold(mc.options.keyShift, a[1]);
            case "slot" -> mc.player.getInventory().selected = Integer.parseInt(a[1]);
            case "scroll" -> { var m = mc.mouseHandler.getClass().getDeclaredMethod("onScroll", long.class, double.class, double.class); m.setAccessible(true); m.invoke(mc.mouseHandler, mc.getWindow().getWindow(), 0.0, Double.parseDouble(a[1])); }
            case "hud" -> mc.options.hideGui = !a[1].equals("on");
            case "fov" -> mc.options.fov().set(Integer.parseInt(a[1]));
            case "scale" -> { mc.options.guiScale().set(Integer.parseInt(a[1])); mc.resizeDisplay(); }
            case "view" -> mc.options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(a[1])]);
            case "inv" -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.level.enabledFeatures(), true));
            case "close" -> { if (mc.screen != null) mc.screen.onClose(); }
            // m1 x y: click in the coordinates of the screen
            case "m1" -> { double x = Double.parseDouble(a[1]), y = Double.parseDouble(a[2]); boolean r = mc.screen.mouseClicked(x, y, 0); if (mc.screen != null) mc.screen.mouseReleased(x, y, 0); say("m1 " + r); }
            case "drag" -> { double x = Double.parseDouble(a[1]), y = Double.parseDouble(a[2]), u = Double.parseDouble(a[3]), v = Double.parseDouble(a[4]); mc.screen.mouseClicked(x, y, 0); for (int i = 1; i <= 10; i++) mc.screen.mouseDragged(x + (u - x) * i / 10, y + (v - y) * i / 10, 0, (u - x) / 10, (v - y) / 10); if (mc.screen != null) mc.screen.mouseReleased(u, v, 0); }
            case "wheel" -> mc.screen.mouseScrolled(Double.parseDouble(a[1]), Double.parseDouble(a[2]), 0, Double.parseDouble(a[3]));
            // press <text of the button>
            case "press" -> { for (var w : all(mc.screen)) if (w.getMessage().getString().equals(rest) && w.active) { boolean r = mc.screen.mouseClicked(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, 0); if (mc.screen != null) mc.screen.mouseReleased(w.getX() + 1, w.getY() + 1, 0); say("press " + rest + " " + r); return; } say("no button " + rest); }
            case "list" -> { for (var w : all(mc.screen)) say("widget " + w.getClass().getSimpleName() + " " + w.getX() + " " + w.getY() + " " + w.getWidth() + "x" + w.getHeight() + " " + w.getMessage().getString().replace('\n', '|')); }
            case "type" -> { for (char c : rest.replace("\\n", "\n").toCharArray()) if (c == '\n') mc.screen.keyPressed(257, 0, 0); else mc.screen.charTyped(c, 0); }
            case "key" -> mc.screen.keyPressed(Integer.parseInt(a[1]), 0, a.length > 2 ? Integer.parseInt(a[2]) : 0);
            case "shot" -> Screenshot.grab(Path.of("").toAbsolutePath().toFile(), a[1] + ".png", mc.getMainRenderTarget(), c -> say(c.getString()));
            case "fps" -> { seconds = Double.parseDouble(a[1]); times = new ArrayList<>(); last = 0; from = System.nanoTime(); }
            case "emi" -> { try { Class.forName("dev.emi.emi.api.EmiApi").getMethod("setSearchText", String.class).invoke(null, rest); } catch (Exception e) { say("no emi " + e); } }
            // hold on|off: keeps the attack button down, as a finger does
            case "hold" -> { mc.options.keyAttack.setDown(rest.equals("on")); if (rest.equals("on")) net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey()); }
            // evil <n>: what a changed game could send
            case "evil" -> {
                var plain = dev.skm4.flags.Presets.plain(dev.skm4.flags.Kind.HANGING);
                var long1 = new java.util.ArrayList<dev.skm4.flags.Layer>();
                for (int i = 0; i < 10; i++) long1.add(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.TEXT, "\u6f22".repeat(96), 1, 2, 3, 4, 5, 6, 7, 8));
                var many = new java.util.ArrayList<dev.skm4.flags.Design>();
                for (int i = 0; i < 8; i++) many.add(new dev.skm4.flags.Design(dev.skm4.flags.Design.Outline.SQUARE, 5, long1));
                var look = switch (rest) {
                    case "none" -> new dev.skm4.flags.Spec(plain.kind(), List.of(), plain.order(), "", plain.dials());
                    case "nocolor" -> new dev.skm4.flags.Spec(plain.kind(), List.of(new dev.skm4.flags.Design(dev.skm4.flags.Design.Outline.SQUARE, 5, List.of(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.STRIPES, "")))), plain.order(), "", plain.dials());
                    // pictures of another mod in the banner folder that are not laid out like a banner
                    case "pattern" -> new dev.skm4.flags.Spec(plain.kind(), List.of(new dev.skm4.flags.Design(dev.skm4.flags.Design.Outline.SQUARE, 5, List.of(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.PATTERN, "supplementaries:flags/cross", 0xFFFFFF)))), plain.order(), "", plain.dials());
                    // a large cloth, made as fine as it gets, with letters that have the widest outline
                    case "slow" -> {
                        var l = new java.util.ArrayList<dev.skm4.flags.Layer>();
                        l.add(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.MARK, "word", 1).with(dev.skm4.flags.Dial.SIZE, 1));
                        l.add(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.TEXT, "a long small line of text", 1).with(dev.skm4.flags.Dial.SIZE, 1));
                        for (int i = 0; i < 8; i++) l.add(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.TEXT, i < 4 ? " " : "I", 0xFFFFFF).with(dev.skm4.flags.Dial.SIZE, 300).with(dev.skm4.flags.Dial.OUTLINE, i * 999));
                        yield dev.skm4.flags.Presets.plain(dev.skm4.flags.Kind.HANGING).with(List.of(new dev.skm4.flags.Design(dev.skm4.flags.Design.Outline.SQUARE, 0x204060, l))).with(dev.skm4.flags.Dial.WIDTH, 96).with(dev.skm4.flags.Dial.HEIGHT, 128);
                    }
                    case "big" -> new dev.skm4.flags.Spec(dev.skm4.flags.Kind.BUNTING, many, plain.order(), "", plain.dials());
                    default -> new dev.skm4.flags.Spec(plain.kind(), List.of(new dev.skm4.flags.Design(dev.skm4.flags.Design.Outline.SQUARE, 5, List.of(dev.skm4.flags.Layer.of(dev.skm4.flags.Layer.Type.TEXT, "b\u200bi\u00a0r\u00b7th\u0301day", 1)))), plain.order(), "", plain.dials());
                };
                var i = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("skm4flags:" + look.kind().item)));
                i.set(dev.skm4.flags.SKM4Flags.LOOK.get(), look);
                mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket(36 + mc.player.getInventory().selected, i));
            }
            // dress: what the design screen sends, whatever state the player is in
            case "dress" -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(new dev.skm4.flags.Net.Dress(false, dev.skm4.flags.Presets.plain(dev.skm4.flags.Kind.BUNTING).with(dev.skm4.flags.Dial.CORD, 0x123456)));
            case "say" -> say(rest);
            case "state" -> say("screen " + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()) + " at " + mc.player.position() + " hand " + mc.player.getMainHandItem() + " entities " + mc.level.getEntityCount());
            case "join" -> { var d = new net.minecraft.client.multiplayer.ServerData("t", a[1], net.minecraft.client.multiplayer.ServerData.Type.OTHER); net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc, net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(a[1]), d, false, null); }
            case "leave" -> { mc.level.disconnect(); mc.disconnect(new net.minecraft.client.gui.screens.TitleScreen()); }
            case "quit" -> mc.stop();
            default -> say("unknown " + s);
        }
    }
    private static List<net.minecraft.client.gui.components.AbstractWidget> all(net.minecraft.client.gui.screens.Screen s) { return s.children().stream().filter(x -> x instanceof net.minecraft.client.gui.components.AbstractWidget).map(x -> (net.minecraft.client.gui.components.AbstractWidget) x).toList(); }
}
