package dev.skm4.flags;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What the game and the server tell each other. */
public final class Net {
    private Net() {}

    /** To the game: the points of the line that has been started. None: it is finished or forgotten. */
    public record Begun(List<Point> points, int slack, int stretch, int length) implements CustomPacketPayload {
        public static final Type<Begun> TYPE = new Type<>(SKM4Flags.id("begun"));
        static final StreamCodec<FriendlyByteBuf, Begun> CODEC = StreamCodec.composite(Point.STREAM.apply(ByteBufCodecs.list(Rules.POINTS)), Begun::points, ByteBufCodecs.VAR_INT, Begun::slack, ByteBufCodecs.VAR_INT, Begun::stretch, ByteBufCodecs.VAR_INT, Begun::length, Begun::new);
        @Override public Type<Begun> type() { return TYPE; }
    }
    /** To the server: how deep the started line shall hang. Below 0: take the last point back. */
    public record Slack(int slack) implements CustomPacketPayload {
        public static final Type<Slack> TYPE = new Type<>(SKM4Flags.id("slack"));
        static final StreamCodec<FriendlyByteBuf, Slack> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Slack::slack, Slack::new);
        @Override public Type<Slack> type() { return TYPE; }
    }
    /** To the server: a new look for the item in this hand. */
    public record Dress(boolean off, Spec look) implements CustomPacketPayload {
        public static final Type<Dress> TYPE = new Type<>(SKM4Flags.id("dress"));
        static final StreamCodec<FriendlyByteBuf, Dress> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Dress::off, Spec.STREAM, Dress::look, Dress::new);
        @Override public Type<Dress> type() { return TYPE; }
    }
    /** To the server: a new look for a piece that hangs. */
    public record Paint(int id, Spec look) implements CustomPacketPayload {
        public static final Type<Paint> TYPE = new Type<>(SKM4Flags.id("paint"));
        static final StreamCodec<FriendlyByteBuf, Paint> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Paint::id, Spec.STREAM, Paint::look, Paint::new);
        @Override public Type<Paint> type() { return TYPE; }
    }
    /** To the server: somebody hits a piece. */
    public record Hit(int id) implements CustomPacketPayload {
        public static final Type<Hit> TYPE = new Type<>(SKM4Flags.id("hit"));
        static final StreamCodec<FriendlyByteBuf, Hit> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Hit::id, Hit::new);
        @Override public Type<Hit> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Begun.TYPE, Begun.CODEC, (m, c) -> { if (FMLEnvironment.dist.isClient()) dev.skm4.flags.client.Hands.begun(m); });
        r.playToServer(Slack.TYPE, Slack.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) { if (m.slack < 0) Placing.back(p); else Placing.slack(p, m.slack); } });
        r.playToServer(Dress.TYPE, Dress.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && often(p)) dress(p, m); });
        r.playToServer(Paint.TYPE, Paint.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p && often(p)) paint(p, m); });
        r.playToServer(Hit.TYPE, Hit.CODEC, (m, c) -> { if (c.player() instanceof ServerPlayer p) hit(p, m); });
    }

    /** At most four changes a second each, with a small reserve. */
    private static final Map<UUID, double[]> OFTEN = new HashMap<>();
    private static boolean often(ServerPlayer p) {
        double now = net.minecraft.Util.getMillis() / 1000.0;
        double[] b = OFTEN.computeIfAbsent(p.getUUID(), u -> new double[] {8, now});
        b[0] = Math.min(8, b[0] + (now - b[1]) * 4);
        b[1] = now;
        if (b[0] < 1) return false;
        b[0]--;
        return true;
    }

    private static void no(ServerPlayer p, Component c) { p.displayClientMessage(c.copy().withStyle(net.minecraft.ChatFormatting.RED), true); }

    /** Dead, or only watching. Whoever has not typed the password yet is a spectator too, and must not touch what the real player holds. */
    private static boolean away(ServerPlayer p) { return p.isSpectator() || !p.isAlive(); }

    private static Spec checked(ServerPlayer p, Spec s) {
        s = s.clean();
        if (s.bytes() > Spec.BYTES) { no(p, Rights.msg("too_big")); return null; }
        Component no = Rights.mayWrite(p, s);
        if (no != null) { no(p, no); return null; }
        return s;
    }

    private static void dress(ServerPlayer p, Dress m) {
        if (away(p)) return;
        ItemStack i = p.getItemInHand(m.off ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!(i.getItem() instanceof FlagItem f) || f.kind != m.look.kind()) return;
        Spec s = checked(p, m.look);
        if (s == null) return;
        if (s.equals(Presets.plain(f.kind))) i.remove(SKM4Flags.LOOK.get()); else i.set(SKM4Flags.LOOK.get(), s);
        i.remove(net.minecraft.core.component.DataComponents.ITEM_NAME);
    }

    private static void paint(ServerPlayer p, Paint m) {
        if (away(p) || !(p.level().getEntity(m.id) instanceof Hung h) || !Rights.reaches(p, h) || !p.isHolding(s -> s.getItem() instanceof KitItem)) return;
        // Never another kind, or a small flag could be turned into a flagpole.
        Spec next = h.spec().painted(m.look);
        Component no = Rights.mayEdit(p, h, next);
        if (no != null) { no(p, no); return; }
        Spec s = checked(p, next);
        if (s == null || s.equals(h.spec())) return;
        h.look(s, p);
        h.sound(true);
    }

    private static void hit(ServerPlayer p, Hit m) {
        if (away(p) || !(p.level().getEntity(m.id) instanceof Hung h) || !Rights.reaches(p, h)) return;
        Component no = Rights.mayTake(p, h);
        if (no != null) { no(p, no); return; }
        h.hit(p);
    }
}
