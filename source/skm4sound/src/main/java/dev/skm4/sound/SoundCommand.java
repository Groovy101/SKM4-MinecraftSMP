package dev.skm4.sound;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.level.ItemLike;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /sound, for operators and the console. */
final class SoundCommand {
    private SoundCommand() {}
    private static final Map<String, Supplier<? extends ItemLike>> THINGS = new java.util.TreeMap<>(Map.of("speaker", SKM4Sound.SPEAKER_ITEM, "mic_stand", SKM4Sound.STAND_ITEM, "console", SKM4Sound.CONSOLE_ITEM, "pa", SKM4Sound.PA_ITEM, "microphone", SKM4Sound.MIC));
    private static final SuggestionProvider<CommandSourceStack> ZONE = (c, b) -> SharedSuggestionProvider.suggest(Zones.of(c.getSource().getServer()).zones.values().stream().map(z -> StringArgumentType.escapeIfRequired(z.name)), b);

    private interface Do { Component run(MinecraftServer s, Zones z, CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }
    private static com.mojang.brigadier.Command<CommandSourceStack> say(Do d) {
        return c -> { MinecraftServer s = c.getSource().getServer(); Component m = d.run(s, Zones.of(s), c); c.getSource().sendSuccess(() -> m, true); return 1; };
    }
    private static Component t(String text) { return Component.literal(text); }
    private static Zones.Zone zone(CommandContext<CommandSourceStack> c, Zones z) throws CommandSyntaxException {
        String n = StringArgumentType.getString(c, "zone");
        Zones.Zone q = z.find(n);
        if (q == null) throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(t("There is no zone " + n)).create();
        return q;
    }
    private static LiteralArgumentBuilder<CommandSourceStack> song(String name, java.util.function.BiConsumer<MinecraftServer, Zones.Zone> f) {
        return literal(name).executes(say((s, z, c) -> { Zones.Zone q = zone(c, z); f.accept(s, q); return t(q.name + ":" + Music.report(s)); }));
    }

    static void register(RegisterCommandsEvent e) {
        var give = literal("give");
        THINGS.forEach((name, item) -> {
            Function<String, Do> hand = zoned -> (s, z, c) -> { ItemStack i = new ItemStack(item.get()); if (zoned != null) i.set(SKM4Sound.ZONE.get(), zone(c, z).name); var p = c.getSource().getPlayerOrException(); String n = i.getHoverName().getString(); if (!p.getInventory().add(i)) p.drop(i, false); return t("Here is your " + n); };
            give.then(literal(name).executes(say(hand.apply(null))).then(argument("zone", StringArgumentType.string()).suggests(ZONE).executes(say(hand.apply("")))));
        });
        e.getDispatcher().register(literal("sound").requires(q -> q.hasPermission(2))
            .then(give)
            .then(literal("list").executes(say((s, z, c) -> {
                StringBuilder b = new StringBuilder("SKM4 Sound is " + (z.off ? "OFF" : "on") + "");
                for (Zones.Zone q : z.zones.values()) {
                    int[] n = new int[4];
                    z.devices.values().forEach(d -> { if (d.zone() == q.id && d.kind() != Kind.PA) n[d.kind().ordinal()]++; });
                    b.append("\n").append(q.name).append(": ").append(n[0]).append(" speakers, ").append(n[1]).append(" stands, ").append(n[2]).append(" consoles, microphone ").append(q.mic).append(" %, music ").append(q.music).append(" %, heard ").append(q.range).append(" blocks away");
                }
                b.append("\nPA devices: ").append(z.devices.values().stream().filter(d -> d.kind() == Kind.PA).count());
                b.append("\nOpen microphones:").append(Live.report(s)).append("\nMusic:").append(Music.report(s)).append("\nSongs: ").append(Library.report);
                b.append("\nMicrophones and PA device: ").append(z.staffOnly ? "staff only" : "everybody");
                b.append("\nStaff besides operators: ").append(z.allowed.isEmpty() ? "nobody" : String.join(", ", z.allowed.values()));
                return t(b.toString());
            })))
            .then(literal("devices").executes(say((s, z, c) -> { StringBuilder b = new StringBuilder(z.devices.size() + " devices"); z.devices.forEach((at, d) -> b.append("\n").append(d.kind()).append(" ").append(at.pos().toShortString()).append(" ").append(at.dimension().location()).append(" ").append(z.zones.containsKey(d.zone()) ? z.zones.get(d.zone()).name : "?").append(" ").append(d.volume()).append(" %").append(d.on() ? " on" : " off")); return t(b.toString()); })))
            .then(literal("off").executes(say((s, z, c) -> { z.off = true; z.setDirty(); Live.silence(s); Music.silence(s); return t("SKM4 Sound is off: no speaker makes a sound, voices work as usual. /sound on brings it back."); })))
            .then(literal("on").executes(say((s, z, c) -> { z.off = false; z.setDirty(); return t("SKM4 Sound is on."); })))
            .then(literal("microphones")
                .then(literal("everyone").executes(say((s, z, c) -> { z.staffOnly = false; z.setDirty(); return t("Everybody can talk through microphones, stands and the PA device. Music and settings stay with staff."); })))
                .then(literal("staff").executes(say((s, z, c) -> { z.staffOnly = true; z.setDirty(); return t("Only staff can talk through the speakers now. /sound microphones everyone opens them again."); }))))
            .then(literal("reload").executes(say((s, z, c) -> { Library.scan(); return t("Looking for songs in " + Library.folder() + ". /sound list shows the result."); })))
            .then(literal("allow").then(argument("player", GameProfileArgument.gameProfile()).executes(say((s, z, c) -> { var who = GameProfileArgument.getGameProfiles(c, "player"); who.forEach(p -> z.allowed.put(p.getId(), p.getName())); z.setDirty(); return t(String.join(", ", who.stream().map(p -> p.getName()).toList()) + " may use the sound devices."); }))))
            .then(literal("deny").then(argument("player", GameProfileArgument.gameProfile()).executes(say((s, z, c) -> { var who = GameProfileArgument.getGameProfiles(c, "player"); who.forEach(p -> z.allowed.remove(p.getId())); z.setDirty(); return t(String.join(", ", who.stream().map(p -> p.getName()).toList()) + " may no longer use the sound devices, unless they are operators."); }))))
            .then(literal("zone").then(argument("zone", StringArgumentType.string()).suggests(ZONE)
                .then(literal("add").executes(say((s, z, c) -> { String n = StringArgumentType.getString(c, "zone").strip(); if (n.isEmpty() || n.length() > Zones.LONGEST || z.zones.size() >= Zones.MOST) return t("A zone needs a name of up to " + Zones.LONGEST + " letters, and there can be " + Zones.MOST + " zones."); return t("Zone " + z.add(n).name + " is there."); })))
                .then(literal("remove").executes(say((s, z, c) -> { Zones.Zone q = zone(c, z); if (z.zones.size() == 1 || z.devices.values().stream().anyMatch(d -> d.zone() == q.id && d.kind() != Kind.PA)) return t("Devices still belong to " + q.name + "."); Music.stop(s, q); z.zones.remove(q.id); z.touch(); return t("Zone " + q.name + " is gone."); })))
                .then(literal("microphone").then(argument("percent", IntegerArgumentType.integer(0, 150)).executes(say((s, z, c) -> { Zones.Zone q = zone(c, z); q.mic = IntegerArgumentType.getInteger(c, "percent"); z.touch(); return t(q.name + ": microphones at " + q.mic + " %"); }))))
                .then(literal("range").then(argument("blocks", IntegerArgumentType.integer(8, 96)).executes(say((s, z, c) -> { Zones.Zone q = zone(c, z); q.range = IntegerArgumentType.getInteger(c, "blocks"); z.touch(); return t(q.name + ": speakers are heard " + q.range + " blocks away"); }))))
                .then(literal("volume").then(argument("percent", IntegerArgumentType.integer(0, 100)).executes(say((s, z, c) -> { Zones.Zone q = zone(c, z); q.music = IntegerArgumentType.getInteger(c, "percent"); z.touch(); return t(q.name + ": music at " + q.music + " %"); }))))))
            .then(literal("music").then(argument("zone", StringArgumentType.string()).suggests(ZONE)
                .then(literal("play").then(argument("song", StringArgumentType.greedyString()).suggests((c, b) -> SharedSuggestionProvider.suggest(Library.tracks(c.getSource().getServer()).stream().map(Net.Track::id), b))
                    .executes(say((s, z, c) -> { Zones.Zone q = zone(c, z); return t(Music.play(s, q, StringArgumentType.getString(c, "song")) ? "Music:" + Music.report(s) : z.off ? "SKM4 Sound is off, /sound on" : "There is no such song. /sound reload looks into the folder again."); }))))
                .then(song("pause", Music::pause)).then(song("stop", Music::stop)).then(song("repeat", Music::repeat)).then(song("next", (s, q) -> Music.skip(s, q, 1))).then(song("back", (s, q) -> Music.skip(s, q, -1))))));
    }
}
