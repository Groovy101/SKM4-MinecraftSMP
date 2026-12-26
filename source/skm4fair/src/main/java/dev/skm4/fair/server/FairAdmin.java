package dev.skm4.fair.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.skm4.fair.FairNet;
import dev.skm4.fair.Hashes;
import dev.skm4.fair.SKM4Fair;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

/** Fills the Fair play page and does what its buttons say. Every packet is checked for operator rights here, whatever the client shows. */
public final class FairAdmin {
    private static final int RECENT = 40;
    /** The packet holds 262,144. */
    private static final int MAX_PAGE = 240_000;
    private static final String EVERYONE = ", for everyone";
    private static long refusedAt;

    private FairAdmin() {
    }

    private static boolean allowed(ServerPlayer admin) {
        return FairServer.server() != null && admin.hasPermissions(2) && FairServer.isReallyThem(admin);
    }

    /** Opens /admin on the page. False when the core isn't there. */
    static boolean open(ServerPlayer admin, String player) {
        if (!allowed(admin) || player.length() > 16 || !ModList.get().isLoaded("skm4core")) {
            return false;
        }
        try {
            Core.open(admin);
        } catch (LinkageError e) {
            return false;
        }
        PacketDistributor.sendToPlayer(admin, new FairNet.PageOpen(player));
        return true;
    }

    /** Only loaded when the core is there. */
    private static final class Core {
        static void open(ServerPlayer admin) {
            dev.skm4.core.admin.AdminServer.open(admin, "");
        }
    }

    public static void page(ServerPlayer admin, String player) {
        if (allowed(admin)) {
            send(admin, player, "", true);
        } else if (FairServer.server() == null && admin.hasPermissions(2)) {
            PacketDistributor.sendToPlayer(admin, new FairNet.PageData("{\"problem\":\"The fair play check only runs on the server.\"}"));
        }
    }

    public static void act(ServerPlayer admin, FairNet.PageAct a) {
        if (!allowed(admin)) {
            long now = System.currentTimeMillis();
            if (now - refusedAt > 60_000) {
                refusedAt = now;
                SKM4Fair.LOG.warn("[SKM4 fair play] {} sent an admin packet without operator rights. Ignored.", admin.getGameProfile().getName());
            }
            return;
        }
        String said;
        boolean ok = true;
        String me = admin.getGameProfile().getName();
        if (a.action().equals("check")) {
            ServerPlayer sp = admin.server.getPlayerList().getPlayerByName(a.player());
            ok = sp != null && FairServer.check(sp);
            said = ok ? "Asked " + a.player() + "'s game. The answer shows up here in a few seconds." : a.player() + " isn't online, or hasn't logged in yet.";
        } else {
            // Two accounts can share a name and even have the same flag, so the page's keys start with the account.
            Flags.Person p = named(a.player()).stream().filter(u -> a.key().startsWith(u + "|")).map(Flags.all()::get).findFirst().orElse(null);
            Flags.Flag f = p == null ? null : p.flags.stream().filter(x -> x.key.equals(a.key().substring(a.key().indexOf('|') + 1))).findFirst().orElse(null);
            Flags.Person mine = Flags.all().get(admin.getUUID());
            if (f == null) {
                ok = false;
                said = "That flag is gone.";
            } else if (!admin.hasPermissions(4) && mine != null && (p == mine || !f.hash.isEmpty() && mine.flags.stream().anyMatch(x -> sameFile(x, f)))) {
                ok = false;
                said = "Another admin has to decide about your own flags.";
            } else {
                switch (a.action()) {
                    case "dismiss" -> {
                        f.dismissedBy = me;
                        f.wasGone = !f.active;
                        Mining.forgive(p, f.key);
                        said = f.key.startsWith("mining") ? "Marked as fine. The count starts again from zero." : f.level == Flags.RED || f.wasGone ? "Marked as fine. You hear about it again if it goes away and comes back."
                            : "Marked as fine. " + p.name + " won't be flagged for this again.";
                    }
                    case "reopen" -> {
                        f.dismissedBy = "";
                        if (!f.hash.isEmpty() && Approved.disallow(f.hash)) {
                            Flags.all().values().forEach(o -> o.flags.stream().filter(x -> sameFile(x, f) && x.dismissedBy.endsWith(EVERYONE)).forEach(x -> x.dismissedBy = ""));
                        }
                        said = "Flagged again.";
                    }
                    case "allow" -> {
                        if (f.hash.isEmpty()) {
                            ok = false;
                            said = "This isn't about a single file.";
                        } else {
                            Approved.allow(f.hash, f.file + " (allowed by " + me + ")");
                            for (Flags.Person other : Flags.all().values()) {
                                other.flags.stream().filter(x -> x.open() && sameFile(x, f)).forEach(x -> x.dismissedBy = me + EVERYONE);
                            }
                            said = f.file + " is allowed for everyone now.";
                        }
                    }
                    default -> {
                        ok = false;
                        said = "Unknown button.";
                    }
                }
                Flags.touch();
                SKM4Fair.LOG.info("[SKM4 fair play] {}: {} {} ({})", me, a.action(), p.name, f.title);
            }
        }
        send(admin, a.player(), said, ok);
    }

    private static boolean sameFile(Flags.Flag a, Flags.Flag b) {
        return !a.hash.isEmpty() && Hashes.key(a.hash).equals(Hashes.key(b.hash));
    }

    /** With MixAuth a bought and a cracked account can have the same name. Whoever is online comes first, then whoever was checked last. */
    static List<UUID> named(String name) {
        return Flags.all().entrySet().stream().filter(e -> e.getValue().name.equalsIgnoreCase(name))
            .sorted(Comparator.comparing((Map.Entry<UUID, Flags.Person> e) -> FairServer.server().getPlayerList().getPlayer(e.getKey()) == null)
                .thenComparingLong(e -> -e.getValue().checked)).map(Map.Entry::getKey).toList();
    }

    private static void send(ServerPlayer admin, String player, String said, boolean ok) {
        JsonObject o = new JsonObject();
        o.addProperty("approved", Approved.size());
        if (!Approved.ready()) {
            o.addProperty("problem", Approved.problem().isEmpty() ? "Reading the pack's mod list..." : Approved.problem());
        }
        JsonObject people = new JsonObject();
        record Row(String name, UUID id, Flags.Flag f) {
        }
        List<Row> rows = new ArrayList<>();
        for (var e : Flags.all().entrySet()) {
            Flags.Person p = e.getValue();
            int level = p.level();
            if (level > 0) {
                JsonObject x = new JsonObject();
                x.addProperty("level", level);
                if (!people.has(p.name) || people.getAsJsonObject(p.name).get("level").getAsInt() < level) {
                    people.add(p.name, x);
                }
                // A few of each, so nobody with fifty odd mods hides the others.
                p.flags.stream().filter(Flags.Flag::open).sorted(Comparator.comparingInt((Flags.Flag f) -> -f.level).thenComparingLong(f -> -f.last)).limit(3)
                    .forEach(f -> rows.add(new Row(p.name, e.getKey(), f)));
            }
        }
        o.add("people", people);
        rows.sort(Comparator.comparingInt((Row r) -> -r.f.level).thenComparingLong(r -> -r.f.last));
        JsonArray recent = new JsonArray();
        rows.stream().limit(RECENT).forEach(r -> {
            JsonObject x = json(r.f, r.id);
            x.addProperty("player", r.name);
            x.addProperty("detail", Judge.clean(r.f.detail, 200));
            recent.add(x);
        });
        o.add("recent", recent);
        if (!player.isEmpty()) {
            o.add("player", player(player));
        }
        if (!said.isEmpty()) {
            o.addProperty("said", said);
            if (!ok) {
                o.addProperty("bad", true);
            }
        }
        String all = o.toString();
        if (all.length() > MAX_PAGE) {
            // More than fits into the packet: thousands of flagged names. The selected player still gets through.
            o.add("people", new JsonObject());
            o.add("recent", new JsonArray());
            JsonArray flags = player.isEmpty() ? new JsonArray() : o.getAsJsonObject("player").getAsJsonArray("flags");
            while ((all = o.toString()).length() > MAX_PAGE && !flags.isEmpty()) {
                flags.remove(flags.size() - 1);
            }
        }
        PacketDistributor.sendToPlayer(admin, new FairNet.PageData(all));
    }

    private static JsonObject player(String name) {
        JsonObject o = new JsonObject();
        List<UUID> ids = named(name);
        ServerPlayer sp = FairServer.server().getPlayerList().getPlayerByName(name);
        UUID id = sp != null ? sp.getUUID() : ids.isEmpty() ? null : ids.getFirst();
        Flags.Person p = id == null ? null : Flags.all().get(id);
        o.addProperty("name", name);
        o.addProperty("uuid", id == null ? "" : id.toString());
        o.addProperty("online", sp != null);
        int level = p == null ? 0 : p.level();
        o.addProperty("level", level);
        o.addProperty("status", status(p, id, sp != null, level));
        if (level == 0 && p != null && p.checked > 0 && !p.silent && !p.partly && !p.judging) {
            o.addProperty("ok", true);
        }
        o.addProperty("mining", p == null ? "" : Mining.summary(p.mining));
        JsonArray flags = new JsonArray();
        if (p != null) {
            p.flags.stream().sorted(Comparator.comparing((Flags.Flag f) -> !f.open()).thenComparingInt(f -> -f.level).thenComparingLong(f -> -f.last))
                .forEach(f -> flags.add(json(f, id)));
            if (!p.extras.isEmpty()) {
                JsonObject x = new JsonObject();
                x.addProperty("key", "extras");
                x.addProperty("level", 0);
                x.addProperty("title", "Also in use, looks harmless");
                x.addProperty("detail", Judge.clean(String.join(", ", p.extras), 600));
                x.addProperty("last", p.checked);
                x.addProperty("note", true);
                flags.add(x);
            }
        }
        ids.stream().filter(u -> !u.equals(id)).forEach(u -> Flags.all().get(u).flags.forEach(f -> {
            JsonObject x = json(f, u);
            x.addProperty("title", f.title + " (other account of this name)");
            flags.add(x);
        }));
        o.add("flags", flags);
        return o;
    }

    static String ago(long time) {
        long min = (System.currentTimeMillis() - time) / 60_000;
        return min < 1 ? "just now" : min < 60 ? min + " min ago" : min < 48 * 60 ? min / 60 + " h ago" : min / 60 / 24 + " days ago";
    }

    static String status(Flags.Person p, UUID id, boolean online, int level) {
        if (id != null && online && FairServer.waiting(id)) {
            return "Waiting for the game's answer...";
        }
        if (p != null && p.judging) {
            return "Looking up unknown files...";
        }
        if (p == null || p.checked == 0) {
            return "Not checked yet.";
        }
        String when = ago(p.checked);
        boolean still = p.flags.stream().anyMatch(f -> f.open() && f.active && f.level == level);
        return "Checked " + when + ". " + (level == 0 ? p.partly ? "Part of the check could not run."
            : p.flags.stream().anyMatch(f -> f.active) ? "Only things that were marked as fine." : "Nothing found." : (level == 2 ? "X-ray" : "Something to look at") + (still ? "." : ", but not at the last check."));
    }

    private static JsonObject json(Flags.Flag f, UUID id) {
        JsonObject x = new JsonObject();
        x.addProperty("key", id + "|" + f.key);
        x.addProperty("level", f.level);
        x.addProperty("title", Judge.clean(f.title, 130));
        x.addProperty("detail", Judge.clean(f.detail, 1000));
        x.addProperty("first", f.first);
        x.addProperty("last", f.last);
        x.addProperty("count", f.count);
        if (!f.active) {
            x.addProperty("gone", true);
        }
        if (!f.open()) {
            x.addProperty("by", f.dismissedBy);
        }
        if (!f.hash.isEmpty()) {
            x.addProperty("allow", true);
            x.addProperty("file", f.file);
        }
        return x;
    }
}
