package dev.skm4.fair.server;

import dev.skm4.fair.Findings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;

/** Turns what a game says about itself into flags. The client only measures; what counts as x-ray is decided here. */
final class Judge {
    /** Per check. More than this is somebody trying to bury the one that matters. */
    private static final int MAX_FLAGS = 40;
    private static final Set<String> GROUND = Set.of("stone", "deepslate", "tuff", "granite", "diorite", "andesite", "dirt", "netherrack");

    /** Control and direction characters, line separators, and half an emoji that a cut left over. */
    private static final Pattern UNWANTED = Pattern.compile("[\\p{C}\\p{Zl}\\p{Zp}\\u00a7]");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{32,40}");

    private Judge() {
    }

    // ---- cleaning up what a client sent ----

    /** Anything in here can be made up, and it ends up on an admin's screen. */
    static void tidy(Findings f) {
        f.items = cut(f.items, 1000);
        for (Findings.Item i : f.items) {
            i.kind = clean(i.kind, 10);
            i.name = clean(i.name, 100);
            i.info = clean(i.info, 300);
            i.hashes = words(i.hashes, 3, 40);
            i.hashes.removeIf(h -> !HASH.matcher(h).matches());
        }
        f.settings = words(f.settings, 10, 500);
        if (f.look == null) {
            f.look = new Findings.Look();
        }
        Findings.Look l = f.look;
        l.failed = words(l.failed, 10, 40);
        l.open = words(l.open, 60, 60);
        l.drawn = words(l.drawn, 60, 60);
        l.bare = words(l.bare, 60, 60);
        l.thick = words(l.thick, 60, 60);
        l.marks = words(l.marks, 60, 90);
        l.openFrom = words(l.openFrom, 5, 100);
        l.drawnFrom = words(l.drawnFrom, 5, 100);
        l.oresFrom = words(l.oresFrom, 5, 100);
        l.marksFrom = words(l.marksFrom, 5, 100);
    }

    private static <T> List<T> cut(List<T> list, int max) {
        List<T> out = new ArrayList<>();
        if (list != null) {
            list.stream().filter(java.util.Objects::nonNull).limit(max).forEach(out::add);
        }
        return out;
    }

    private static List<String> words(List<String> list, int max, int length) {
        List<String> out = cut(list, max);
        out.replaceAll(s -> clean(s, length));
        return out;
    }

    static String clean(String s, int max) {
        s = s == null ? "" : s.length() > max ? s.substring(0, max) : s;
        return UNWANTED.matcher(s).replaceAll("");
    }

    // ---- verdicts ----

    static void report(ServerPlayer sp, Findings f) {
        UUID id = sp.getUUID();
        String name = sp.getGameProfile().getName();
        Flags.Person p = Flags.of(id, name);
        p.checked = System.currentTimeMillis();
        p.silent = false;
        Flags.touch();
        // Flagged before, and now in the pack or allowed for everyone.
        f.items.stream().filter(i -> Approved.find(i.name, i.hashes) != null).forEach(i -> settled(p, i));
        List<Flags.Flag> sure = new ArrayList<>();
        look(f.look, sure);
        settings(f.settings, sure);
        List<String> notes = new ArrayList<>();
        if (!f.look.failed.isEmpty()) {
            notes.add("part of the check could not run: " + String.join(", ", f.look.failed));
        }
        p.partly = !f.look.failed.isEmpty();
        boolean looked = f.look.failed.isEmpty();
        boolean listed = !f.look.failed.contains("mods") && !f.look.failed.contains("Java add-ons");
        int turn = ++p.turn;
        if (strange(f).isEmpty()) {
            conclude(p, sure, notes, looked, listed);
            return;
        }
        p.judging = true;
        // What the game really draws needs no second opinion. For files, first make sure the list is up to date.
        found(p, sure);
        Approved.refresh(false).copy().completeOnTimeout(null, 60, TimeUnit.SECONDS).thenCompose(v ->
            Modrinth.look(p, strange(f).stream().filter(i -> !i.kind.equals("pack") && !i.kind.equals("shader") && !i.hashes.isEmpty()).map(i -> i.hashes.getFirst()).toList())
        ).whenComplete((v, e) -> {
            var server = FairServer.server();
            if (server != null) {
                server.execute(() -> {
                    if (p.turn != turn) {
                        return; // There is a newer answer.
                    }
                    List<Flags.Flag> all = new ArrayList<>(sure);
                    for (Findings.Item i : strange(f)) {
                        int before = all.size();
                        // A pack that is already named above needn't be named as harmless below.
                        if (!i.kind.equals("pack") || Stream.of(f.look.openFrom, f.look.drawnFrom, f.look.oresFrom, f.look.marksFrom).noneMatch(l -> l.contains(i.name))) {
                            file(i, all, notes);
                        }
                        if (all.size() == before && Approved.ready() && !Modrinth.pending(i.hashes.isEmpty() ? "" : i.hashes.getFirst())) {
                            settled(p, i);
                        }
                    }
                    boolean list = Approved.ready();
                    p.partly |= !list;
                    conclude(p, all, notes, looked, listed && list);
                });
            }
        });
    }

    private static String key(Findings.Item i) {
        return i.kind + ":" + (i.hashes.isEmpty() ? i.name : dev.skm4.fair.Hashes.key(i.hashes.getFirst()));
    }

    /** It turned out harmless, so nobody has to look at it any more. Red stays: somebody should have seen that. */
    private static void settled(Flags.Person p, Findings.Item i) {
        String key = key(i);
        p.flags.removeIf(f -> f.level == Flags.YELLOW && f.open() && f.key.equals(key));
    }

    private static List<Findings.Item> strange(Findings f) {
        return f.items.stream().filter(i -> Approved.find(i.name, i.hashes) == null).toList();
    }

    /** Counts what is there now, and marks everything else as gone. Gone is not forgotten: it was in use. */
    private static void conclude(Flags.Person p, List<Flags.Flag> flags, List<String> notes, boolean looked, boolean listed) {
        p.judging = false;
        flags.sort(Comparator.comparingInt(f -> -f.level));
        if (flags.size() > MAX_FLAGS) {
            notes.add((flags.size() - MAX_FLAGS) + " more files that aren't in the pack");
            flags = flags.subList(0, MAX_FLAGS);
        }
        Set<String> now = new HashSet<>();
        flags.forEach(f -> now.add(f.key));
        found(p, flags.stream().filter(f -> f.level == Flags.RED).toList());
        List<Flags.Flag> yellow = flags.stream().filter(f -> f.level != Flags.RED).filter(f -> Flags.add(p, f)).toList();
        boolean files = FairConfig.get().alertUnknownFiles;
        FairServer.alertYellow(p.name, yellow.stream().filter(f -> files || f.file.isEmpty()).toList(), true);
        FairServer.alertYellow(p.name, yellow.stream().filter(f -> !files && !f.file.isEmpty()).toList(), false);
        for (Flags.Flag f : p.flags) {
            // What could not be checked this time is not gone.
            f.active &= now.contains(f.key) || f.key.startsWith("mining") || !(f.hash.isEmpty() ? looked : listed);
        }
        p.extras = new ArrayList<>(notes);
        Flags.touch();
    }

    private static void found(Flags.Person p, List<Flags.Flag> red) {
        FairServer.alert(p.name, red.stream().filter(f -> f.level == Flags.RED).filter(f -> Flags.add(p, f)).toList());
    }

    static void silent(Flags.Person p) {
        Flags.Flag f = flag("silent", Flags.YELLOW, "The game doesn't answer the check",
            "Asked twice without an answer. A very slow computer can do that; so can someone who blocks the check.");
        if (Flags.add(p, f)) {
            FairServer.alertYellow(p.name, List.of(f), true);
        }
    }

    private static void look(Findings.Look l, List<Flags.Flag> out) {
        if (!l.open.isEmpty()) {
            boolean ground = l.open.size() >= 2 || GROUND.contains(l.open.getFirst());
            out.add(flag("open:" + String.join(",", l.openFrom), ground ? Flags.RED : Flags.YELLOW, "Can see through the ground",
                from(l.openFrom) + "See-through in this player's game: " + some(l.open) + "."));
        }
        boolean many = l.drawn.size() >= 3;
        if (many || l.hollow || l.sealed >= 3) {
            List<String> why = new ArrayList<>();
            if (many) {
                why.add("it draws ores that have rock on all sides, or hides the rock (" + some(l.drawn) + ")");
            }
            if (l.sealed >= 3) {
                why.add("it drew something inside " + l.sealed + " pieces of ground that are solid all through");
            }
            if (l.hollow) {
                why.add("it no longer skips what lies behind solid rock");
            }
            out.add(flag("drawn:" + String.join(",", l.drawnFrom), Flags.RED, "X-ray is switched on", from(l.drawnFrom) + "This player's game shows what is inside the ground: " + String.join("; ", why) + "."));
        } else if (!l.drawn.isEmpty()) {
            out.add(flag("odd:" + String.join(",", l.drawnFrom), Flags.YELLOW, "Some blocks are drawn oddly", from(l.drawnFrom) + "Not enough to call it x-ray: " + some(l.drawn) + "."));
        }
        if (l.bare.size() >= 3) {
            out.add(flag("bare:" + String.join(",", l.oresFrom), Flags.RED, "X-ray resource pack",
                from(l.oresFrom) + l.bare.size() + " ores show through rock as soon as the camera is inside it, as with a free camera or spectator mode."));
        }
        if (l.thick.size() >= 3) {
            out.add(flag("thick:" + String.join(",", l.oresFrom), Flags.YELLOW, "3D ore pack",
                from(l.oresFrom) + "Its ores would also show through rock with a free camera. Most people only like how it looks."));
        }
        if (!l.marks.isEmpty()) {
            out.add(flag("marks:" + String.join(",", l.marksFrom), Flags.YELLOW, "A pack marks ores",
                from(l.marksFrom) + "It ties particles, sounds or light to ores, which can give away where they are: " + some(l.marks) + "."));
        }
    }

    private static String from(List<String> packs) {
        return packs.isEmpty() ? "" : "Comes from " + String.join(", ", packs) + ". ";
    }

    private static void settings(List<String> settings, List<Flags.Flag> out) {
        List<String> hidden = List.of();
        boolean storesOres = false;
        for (String s : settings) {
            int eq = s.indexOf('=');
            String key = eq < 0 ? s : s.substring(0, eq);
            String value = eq < 0 ? "" : s.substring(eq + 1);
            if (key.equals("java")) {
                out.add(flag("java:" + value, Flags.YELLOW, "Unusual Java option: " + value, value.contains("ignorePatchDiscrepancies")
                    ? "The launcher sets this when Minecraft itself was changed (\"jar mods\"). Ask what was added."
                    : "It loads code into the game that isn't in the mods folder. Ask what it is for."));
            } else if (key.equals("ignoredRenderBlockCsv")) {
                hidden = GROUND.stream().filter(g -> (value + ",").matches(".*minecraft:" + g + "[\\],{\\s].*")).sorted().toList();
            } else if (key.equals("worldCompression")) {
                storesOres = value.contains("MERGE_SAME_BLOCKS");
            }
        }
        if (!hidden.isEmpty()) {
            out.add(flag("dh:ground", storesOres ? Flags.RED : Flags.YELLOW, "Distant Horizons hides the ground",
                "It was set to leave out " + some(hidden) + (storesOres ? " and to keep buried ores, so ores in the distance show." : ", so caves in the distance can show.")));
        } else if (storesOres) {
            out.add(flag("dh:ores", Flags.YELLOW, "Distant Horizons keeps buried ores",
                "Its worldCompression setting was changed from VISUALLY_EQUAL to MERGE_SAME_BLOCKS, which stores them too. It is also just a quality setting."));
        }
    }

    private static void file(Findings.Item i, List<Flags.Flag> out, List<String> notes) {
        String hash = i.hashes.isEmpty() ? "" : i.hashes.getFirst();
        Modrinth.Entry m = Modrinth.get(hash);
        String known = m.title().isEmpty() ? "" : " Modrinth knows it as \"" + m.title() + "\": " + m.about() + (m.about().matches(".*[.!?\\])]") ? "" : ".");
        if (i.kind.equals("pack") || i.kind.equals("shader")) {
            // What a pack does was looked at above. A clean one is none of our business.
            notes.add(i.name + (i.kind.equals("pack") ? " (resource pack)" : " (shader pack)"));
            return;
        }
        if (!Approved.ready() && !(i.kind.equals("mod") && Known.isXray(i.info, false))) {
            notes.add(i.name + " (can't tell if it's in the pack: the list could not be read)");
            return;
        }
        if (Approved.isPackProject(m.project())) {
            notes.add(i.name + " (another version of " + m.title() + ")");
            return;
        }
        boolean sign = i.showsCaves || i.findsOres || Known.isSuspect(m);
        String about = Known.about(i.info);
        if (Modrinth.pending(hash) && i.kind.equals("mod") && !sign && !i.drawsBlocks && about.isEmpty() && !Known.isXray(i.info, false) && !Approved.isPackFile(i.name)) {
            notes.add(i.name + " (extra mod; Modrinth can't be asked right now what it is)");
            return;
        }
        if (i.kind.equals("mod") && !m.title().isEmpty() && !sign && !i.drawsBlocks && about.isEmpty() && !Known.isXray(i.info, false)) {
            // Modrinth knows it and nothing about it smells of x-ray. Flagging every friend's inventory mod would teach admins to look away.
            notes.add(i.name + " (extra mod, \"" + m.title() + "\" on Modrinth)");
            return;
        }
        Flags.Flag f;
        String key = key(i);
        if (i.kind.equals("agent")) {
            f = flag(key, Flags.YELLOW, "Unknown Java add-on: " + i.name,
                "The launcher loads it into the game. Launchers use such files for logging in (authlib-injector), so ask before you judge." + known);
        } else if (Known.isXray(i.info, sign)) {
            f = flag(key, Flags.RED, "X-ray mod: " + i.name, "Its mod id is " + i.info + ", a known x-ray mod or cheat client." + known);
        } else {
            StringBuilder d = new StringBuilder();
            if (Approved.isPackFile(i.name)) {
                d.append("It has the name of a file from the pack, but not its content: damaged, or changed by someone. ")
                    .append("Deleting it and starting the launcher again brings the right one back.");
            } else {
                d.append(about.isEmpty() ? "Not one of the mods in SKM4." : "Not one of the mods in SKM4. This is " + about + ".");
            }
            d.append(known);
            if (!i.info.isEmpty()) {
                d.append(" Mod id: ").append(i.info).append('.');
            }
            if (i.showsCaves) {
                d.append(" It makes the game draw caves that are hidden behind solid rock, which cheat clients do.");
            } else if (i.drawsBlocks) {
                d.append(" It changes how blocks are drawn. X-ray mods do that, but so do many that make the game faster or prettier.");
            }
            if (i.findsOres) {
                d.append(" It has a list of ores and draws in the world. Ore finders do that, and some big content mods.");
            }
            if (i.changed) {
                d.append(" The file was changed while the game was running.");
            }
            f = flag(key, Flags.YELLOW, (Approved.isPackFile(i.name) ? "Changed copy of " : "Extra mod: ") + i.name, d.toString());
        }
        f.hash = hash;
        f.file = i.name;
        out.add(f);
    }

    static Flags.Flag flag(String key, int level, String title, String detail) {
        Flags.Flag f = new Flags.Flag();
        f.key = clean(key, 200);
        f.level = level;
        f.title = title;
        f.detail = detail;
        return f;
    }

    /** "stone, dirt, tuff and 9 more" */
    private static String some(List<String> all) {
        int n = Math.min(4, all.size());
        String s = String.join(", ", all.subList(0, n));
        return all.size() > n ? s + " and " + (all.size() - n) + " more" : s;
    }
}
