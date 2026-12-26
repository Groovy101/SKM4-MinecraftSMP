package dev.skm4.flags;

import dev.skm4.flags.compat.Craft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Hanging things up. The server itself keeps the points that a player has clicked, so a game cannot claim others. */
public final class Placing {
    private Placing() {}

    private static final class Started {
        Level level;
        Kind kind;
        int slack;
        final List<Point> points = new ArrayList<>();
    }
    private static final Map<UUID, Started> STARTED = new HashMap<>();

    static void listen(IEventBus bus) {
        bus.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 100 == 0) Index.of(e.getServer()).tick(e.getServer());
            if (e.getServer().getTickCount() % 5 == 0 && !STARTED.isEmpty()) for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                Started s = STARTED.get(p.getUUID());
                // Another item in the hand, another world, or gone too far: the line is forgotten.
                if (s != null && (s.level != p.level() || !holds(p, s.kind) || p.isDeadOrDying()
                        || Craft.into(p.level(), s.points.getLast().at(), p.position()).distanceTo(s.points.getLast().at()) > Rules.STRETCH.get() + 16)) forget(p);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> STARTED.remove(e.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent e) -> STARTED.clear());
    }

    private static boolean holds(ServerPlayer p, Kind k) {
        return p.getMainHandItem().getItem() instanceof FlagItem a && a.kind == k || p.getOffhandItem().getItem() instanceof FlagItem b && b.kind == k;
    }

    private static void say(ServerPlayer p, Component c) { p.displayClientMessage(c, true); }
    private static void no(ServerPlayer p, Component c) { say(p, c.copy().withStyle(net.minecraft.ChatFormatting.RED)); }

    static void click(ServerPlayer p, ItemStack stack, UseOnContext c) {
        Spec spec = FlagItem.spec(stack).clean();
        Kind k = spec.kind();
        if (!p.mayUseItemAt(c.getClickedPos(), c.getClickedFace(), stack)) { no(p, Rights.msg("no_build")); return; }
        if (c.getLevel().getBlockState(c.getClickedPos()).canBeReplaced()) { no(p, Rights.msg("not_here")); return; }
        Component no = Rights.mayWrite(p, spec);
        if (no != null) { no(p, no); return; }
        if (k.line) line(p, stack, spec, c); else single(p, stack, spec, c);
    }

    private static void single(ServerPlayer p, ItemStack stack, Spec spec, UseOnContext c) {
        Kind k = spec.kind();
        Direction f = c.getClickedFace();
        if (f == Direction.DOWN && k == Kind.POLE || f == Direction.UP && (k == Kind.HANGING || k == Kind.STREAMER)) { no(p, Rights.msg(f == Direction.UP ? "needs_wall" : "needs_floor")); return; }
        boolean neat = p.isSecondaryUseActive();
        Point at = Point.clicked(c.getLevel(), c.getClickedPos(), c.getClickLocation(), f, neat);
        float turn = p.getYRot() + 180;
        if (neat) turn = Math.round(turn / 45) * 45;
        if (f.getAxis().isHorizontal() && k != Kind.POLE) {
            float out = f.toYRot();
            // A flag on a wall points at whoever hangs it, a banner lies flat against it.
            turn = k == Kind.HANGING || neat ? out : out + Mth.clamp(Mth.wrapDegrees(turn - out), -60, 60);
        }
        Hung h = Hung.create(c.getLevel(), spec, List.of(at), turn, p);
        Component no = Rights.mayBuild(p, h.span(spec), 0);
        if (no == null) no = Rights.room(p, at.at());
        if (no != null) { no(p, no); return; }
        put(p, stack, h);
    }

    private static void put(ServerPlayer p, ItemStack stack, Hung h) {
        if (!p.level().addFreshEntity(h)) return;
        h.sound(true);
        if (!p.hasInfiniteMaterials()) stack.shrink(1);
        SKM4Flags.LOG.info("{} hung up a {} at {}: \"{}\"", p.getGameProfile().getName(), h.spec().kind().item, h.where(), h.spec().text());
    }

    private static void line(ServerPlayer p, ItemStack stack, Spec spec, UseOnContext c) {
        Point at = Point.clicked(c.getLevel(), c.getClickedPos(), c.getClickLocation(), c.getClickedFace(), false);
        Started s = STARTED.get(p.getUUID());
        if (s != null && (s.level != p.level() || s.kind != spec.kind())) s = null;
        if (s == null) {
            Component no = Rights.mayBuild(p, List.of(at.at()), 0);
            if (no == null) no = Rights.room(p, at.at());
            if (no != null) { no(p, no); return; }
            s = new Started();
            s.level = p.level();
            s.kind = spec.kind();
            s.slack = spec.get(Dial.SLACK);
            s.points.add(at);
            STARTED.put(p.getUUID(), s);
            p.level().playSound(null, c.getClickedPos(), SKM4Flags.RUSTLE.get(), net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 1.2F);
            tell(p, s);
            return;
        }
        List<Vec3> all = new ArrayList<>(s.points.stream().map(Point::at).toList());
        Vec3 last = all.getLast();
        if (!Craft.together(p.level(), last, at.at())) { no(p, Rights.msg("other_craft")); return; }
        double d = last.distanceTo(at.at());
        if (d < 0.4) { no(p, Rights.msg("too_near")); return; }
        if (d > Rules.STRETCH.get()) { no(p, Rights.msg("too_long", Rules.STRETCH.get())); return; }
        all.add(at.at());
        if (Curve.length(all) > Rules.LENGTH.get()) { no(p, Rights.msg("too_long_all", Rules.LENGTH.get())); return; }
        Component no = Rights.mayBuild(p, List.of(last, at.at()), s.slack);
        if (no != null) { no(p, no); return; }
        s.points.add(at);
        if (p.isSecondaryUseActive() && s.points.size() < Rules.POINTS) { tell(p, s); return; }
        for (Point x : s.points) if (!x.holds(p.level(), Vec3.ZERO)) { no(p, Rights.msg("point_gone")); forget(p); return; }
        // Once more for the whole line: somebody may have claimed land under it meanwhile, and the slack may be another.
        no = Rights.mayBuild(p, s.points.stream().map(Point::at).toList(), s.slack);
        if (no == null) no = Rights.room(p, s.points.getFirst().at());
        if (no != null) { no(p, no); forget(p); return; }
        Hung h = Hung.create(p.level(), spec.with(Dial.SLACK, s.slack), s.points, 0, p);
        forget(p);
        put(p, stack, h);
    }

    private static void tell(ServerPlayer p, Started s) {
        PacketDistributor.sendToPlayer(p, new Net.Begun(s == null ? List.of() : List.copyOf(s.points), s == null ? 0 : s.slack, Rules.STRETCH.get(), Rules.LENGTH.get()));
    }
    private static void forget(ServerPlayer p) { if (STARTED.remove(p.getUUID()) != null) tell(p, null); }

    static void slack(ServerPlayer p, int v) {
        Started s = STARTED.get(p.getUUID());
        if (s != null) s.slack = Mth.clamp(v, 0, 100);
    }

    /** Takes the last point back. */
    static void back(ServerPlayer p) {
        Started s = STARTED.get(p.getUUID());
        if (s == null) return;
        s.points.removeLast();
        if (s.points.isEmpty()) forget(p); else tell(p, s);
    }
}
