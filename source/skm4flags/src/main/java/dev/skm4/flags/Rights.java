package dev.skm4.flags;

import dev.skm4.flags.compat.Claims;
import dev.skm4.flags.compat.Craft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Who may do what. Only ever asked on the server. Every question answers null for yes, or the reason why not. */
public final class Rights {
    private static final boolean CLAIMS = ModList.get().isLoaded("ftbchunks");
    private Rights() {}

    public static boolean operator(ServerPlayer p) { return p.hasPermissions(2); }

    public static Component msg(String key, Object... args) { return Component.translatable("msg.skm4flags." + key, args); }

    /** One place in every chunk that the line passes, as the players see it. */
    private static Set<BlockPos> chunks(Level level, List<Vec3> points, int slack) {
        Set<Long> seen = new java.util.HashSet<>();
        Set<BlockPos> all = new LinkedHashSet<>();
        for (int i = 0; i < points.size(); i++) {
            Vec3 a = points.get(Math.max(0, i - 1)), b = points.get(i);
            double sag = Curve.sag(a, b, slack);
            int n = i == 0 ? 0 : (int) Math.ceil(a.distanceTo(b));
            for (int k = 0; k <= n; k++) {
                BlockPos p = BlockPos.containing(Craft.toWorld(level, n == 0 ? b : Curve.at(a, b, sag, k / (double) n)));
                if (seen.add(net.minecraft.world.level.ChunkPos.asLong(p))) all.add(p);
            }
        }
        return all;
    }

    public static Component mayBuild(ServerPlayer p, List<Vec3> points, int slack) {
        if (p instanceof FakePlayer || p.isSpectator() || !p.mayBuild()) return msg("no_build");
        for (BlockPos at : chunks(p.level(), points, slack)) {
            if (!p.level().mayInteract(p, at)) return msg("protected");
            if (CLAIMS && Claims.mayNotEdit(p, at)) {
                Component owner = Claims.owner(p.level(), at);
                return owner == null ? msg("protected") : msg("claimed", owner);
            }
        }
        return null;
    }

    /** A line has lost a corner and now goes straight on. Does it pass claimed land that it did not pass before? Nobody is there who could be asked. */
    static boolean trespasses(Level level, List<Vec3> before, List<Vec3> after, int slack) {
        if (!CLAIMS) return false;
        Set<Long> old = new java.util.HashSet<>();
        for (BlockPos at : chunks(level, before, slack)) old.add(net.minecraft.world.level.ChunkPos.asLong(at));
        for (BlockPos at : chunks(level, after, slack)) if (!old.contains(net.minecraft.world.level.ChunkPos.asLong(at)) && Claims.owner(level, at) != null) return true;
        return false;
    }

    /** Take down: whoever may build at all of it, whoever hung it, and whoever owns land that it passes. */
    public static Component mayTake(ServerPlayer p, Hung h) {
        if (p instanceof FakePlayer || p.isSpectator() || !p.mayBuild()) return msg("no_build");
        if (operator(p) || p.getUUID().equals(h.owner())) return null;
        Component no = mayBuild(p, h.span(h.spec()), h.sag(h.spec()));
        if (no == null) return null;
        if (CLAIMS) for (BlockPos at : chunks(p.level(), h.span(h.spec()), h.sag(h.spec()))) if (Claims.owner(p.level(), at) != null && !Claims.mayNotEdit(p, at)) return null;
        return no;
    }

    /** Change the look: on claimed land whoever may build there, elsewhere only who hung it. */
    public static Component mayEdit(ServerPlayer p, Hung h, Spec next) {
        Component no = mayBuild(p, h.span(next), h.sag(next));
        if (no != null) return no;
        if (operator(p) || h.owner() == null || p.getUUID().equals(h.owner())) return null;
        if (CLAIMS && Claims.owner(p.level(), BlockPos.containing(Craft.toWorld(p.level(), h.position()))) != null) return null;
        return msg("not_yours", h.ownerName());
    }

    /** Is there anything in the look that this player may not write? */
    public static Component mayWrite(ServerPlayer p, Spec s) {
        String t = s.text();
        if (t.isBlank() || operator(p)) return null;
        if (!Rules.TEXT.get()) return msg("no_text");
        // Also as it is read: the order of the layers says nothing about where their text stands.
        if (Rules.blocked(t) != null) return msg("blocked_word");
        for (Design d : s.designs()) if (Rules.blocked(d.read()) != null) return msg("blocked_word");
        return null;
    }

    public static Component room(ServerPlayer p, Vec3 at) {
        if (operator(p)) return null;
        Index index = Index.of(p.server);
        if (index.count(p.getUUID()) >= Rules.PER_PLAYER.get()) return msg("too_many", Rules.PER_PLAYER.get());
        if (index.inChunk(p.level().dimension(), BlockPos.containing(at)) >= Rules.PER_CHUNK.get()) return msg("chunk_full", Rules.PER_CHUNK.get());
        return null;
    }

    /** Is the player close enough to touch it? */
    public static boolean reaches(ServerPlayer p, Hung h) {
        Vec3 eye = Craft.into(p.level(), h.position(), p.getEyePosition());
        double far = Math.max(p.blockInteractionRange(), p.entityInteractionRange()) + 2;
        List<Vec3> places = h.places();
        if (places.size() > 1) return Curve.near(places, h.spec().get(Dial.SLACK), h.spec().blocks(Dial.HEIGHT), eye) <= far * far;
        double d = h.reach();
        return eye.distanceToSqr(h.position()) <= (far + d) * (far + d);
    }
}
