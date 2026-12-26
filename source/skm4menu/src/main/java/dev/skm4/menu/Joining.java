package dev.skm4.menu;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.List;

/** Joining a world: whether it is happening, how it ended, and whether the server answers again. */
final class Joining {
    /** Message keys NeoForge and the game use when the mods of the player and the server differ. */
    private static final List<String> MISMATCH = List.of("neoforge.network.negotiation.", "neoforge.network.registries.sync.", "neoforge.network.data_maps.missing",
            "neoforge.network.extensible_enums.", "neoforge.network.feature_flags.", "fml.modmismatch", "fml.menu.multiplayer.missingdatapackregistries");

    record Notice(String head, List<String> lines, boolean said, String again) {}

    /** The screen may show "loading terrain" twice, so joining only ends some time after it closed. */
    private static final long GRACE = 5000;
    private static boolean on, server;
    private static long closedAt, since;
    static String notice = "other", said = "";

    private static ServerAddress lastAddress;
    private static ServerData lastServer;

    private Joining() {}

    static boolean active() { return on && (closedAt == 0 || Util.getMillis() - closedAt < GRACE); }
    static double seconds() { return (Util.getMillis() - since) / 1000.; }
    static boolean toServer() { return server; }

    static void opening(Screen from, Screen to) {
        if (to instanceof DisconnectedScreen d) {
            notice = noticeOf(d.getTitle(), ((dev.skm4.menu.mixin.DisconnectedAccessor) d).skm4menu$details().reason());
            said = ((dev.skm4.menu.mixin.DisconnectedAccessor) d).skm4menu$details().reason().getString();
            on = false;
            silent = reopened = false;
            askAt = Util.getMillis() + 3000;
        } else if (to instanceof ConnectScreen || to instanceof LevelLoadingScreen) {
            if (!active()) since = Util.getMillis();
            server = to instanceof ConnectScreen;
            if (!server) lastServer = null;
            on = true;
            closedAt = 0;
        } else if (to instanceof ReceivingLevelScreen) {
            on = active();
            closedAt = 0;
        } else if (to instanceof TitleScreen || to != null && Boards.of(to) != null) on = false;
    }

    static void closing(Screen s) {
        if (!(s instanceof ReceivingLevelScreen)) return;
        // the game opens this screen twice in a row and reports the first one as closed while the second is up
        Minecraft mc = Minecraft.getInstance();
        mc.tell(() -> { if (!(mc.screen instanceof ReceivingLevelScreen)) closedAt = Util.getMillis(); });
    }

    /** Called when the game starts to connect, from the button, the list or a direct address. */
    public static void remember(ServerAddress a, ServerData d) { lastAddress = a; lastServer = d; }

    /** Is it our own server? */
    static boolean home() { return lastServer != null && (lastServer.name.toUpperCase(java.util.Locale.ROOT).contains("SKM4") || !Settings.server.isEmpty() && lastServer.ip.equalsIgnoreCase(Settings.server)); }

    static boolean canRetry() { return lastServer != null; }
    static void retry(Screen parent) { if (lastServer != null) ConnectScreen.startConnecting(parent, Minecraft.getInstance(), lastAddress, lastServer, false, null); }

    /** The SKM4 server: from the settings, or the entry of the server list with that name. Null if there is none. */
    static ServerData skm4() {
        if (!Settings.server.isEmpty()) return new ServerData("SKM4", Settings.server, ServerData.Type.OTHER);
        ServerList list = new ServerList(Minecraft.getInstance());
        list.load();
        for (int i = 0; i < list.size(); i++) if (list.get(i).name.toUpperCase(java.util.Locale.ROOT).contains("SKM4")) return list.get(i);
        return null;
    }

    private static String noticeOf(Component title, Component reason) {
        String why = reason.getContents() instanceof TranslatableContents t ? t.getKey() : "";
        if (why.equals("multiplayer.disconnect.server_full")) return "full";
        if (MISMATCH.stream().anyMatch(why::startsWith) || why.startsWith("multiplayer.disconnect.outdated") || why.equals("multiplayer.disconnect.incompatible")) return "mods";
        if (why.equals("multiplayer.disconnect.slow_login") || why.equals("disconnect.timeout") && active()) return "timeout";
        // messages the game writes itself when the line drops, not something the server said
        boolean game = why.equals("disconnect.genericReason") || why.equals("disconnect.endOfStream") || why.equals("disconnect.timeout") || why.equals("disconnect.unknownHost");
        if (game && title.getContents() instanceof TranslatableContents t && t.getKey().equals("connect.failed")) return "offline";
        // a normal server stop arrives as "generic"
        if (game || why.equals("multiplayer.disconnect.server_shutdown") || why.equals("multiplayer.disconnect.generic") || why.equals("disconnect.closed")) return "lost";
        if (why.equals("multiplayer.disconnect.not_whitelisted")) return "list";
        return "other";
    }

    static Notice text() {
        if (reopened) return new Notice("WE'RE OPEN!", List.of("SKM4 IS ONLINE.", "THE DOORS ARE OPEN."), false, "JOIN NOW");
        return switch (notice) {
            case "offline" -> new Notice("SCHOOL'S CLOSED", List.of("SKM4 IS NOT ANSWERING.", "IT MAY BE OFF OR STILL STARTING."), false, "TRY AGAIN");
            case "full" -> new Notice("SCHOOL'S FULL", List.of("EVERY SEAT IS TAKEN.", "TRY AGAIN WHEN SOMEONE LEAVES."), false, "TRY AGAIN");
            case "timeout" -> new Notice("TOOK TOO LONG", List.of("LOADING RAN OUT OF TIME.", "STILL STUCK? TELL AN ADMIN."), false, "TRY AGAIN");
            case "lost" -> new Notice("LOST CONNECTION", List.of("SKM4 STOPPED ANSWERING.", "IT MAY BE RESTARTING."), false, "TRY AGAIN");
            case "mods" -> new Notice("MODS DON'T MATCH", List.of("YOUR PACK IS OUT OF DATE.", "RESTART THE GAME TO UPDATE IT."), false, "QUIT GAME");
            case "list" -> new Notice("NOT ON THE LIST", List.of("THIS SERVER ONLY LETS IN", "PLAYERS ON ITS LIST. ASK AN ADMIN."), false, "TRY AGAIN");
            default -> new Notice("SENT OUTSIDE", List.of("THE SERVER SAYS:"), true, "TRY AGAIN");
        };
    }

    /* ---------- is it back? ---------- */

    private static final ServerStatusPinger PINGER = new ServerStatusPinger();
    private static boolean silent, asking;
    static boolean reopened;
    private static long askAt;

    /** On the notice "closed" or "lost": asks the server now and then. It has to have been silent first, so that an old answer does not count. */
    static void ask() {
        PINGER.tick();
        if (reopened || lastServer == null || !(notice.equals("offline") || notice.equals("lost")) || asking || Util.getMillis() < askAt) return;
        asking = true;
        ServerData d = new ServerData(lastServer.name, lastServer.ip, ServerData.Type.OTHER);
        long began = Util.getMillis();
        Runnable no = () -> Minecraft.getInstance().execute(() -> { if (asking) { silent = true; asking = false; askAt = Util.getMillis() + 5000; } });
        Util.nonCriticalIoPool().execute(() -> {
            boolean[] answered = {false};
            try {
                PINGER.pingServer(d, () -> {}, () -> { answered[0] = true; Minecraft.getInstance().execute(() -> { asking = false; if (silent || notice.equals("lost")) reopened = true; askAt = Util.getMillis() + 5000; }); });
                while (!answered[0] && Util.getMillis() - began < 6000) Thread.sleep(200);
            } catch (Exception e) {
                SKM4Menu.LOG.debug("[SKM4 Menu] No answer from the server", e);
            }
            if (!answered[0]) no.run();
        });
    }
}
