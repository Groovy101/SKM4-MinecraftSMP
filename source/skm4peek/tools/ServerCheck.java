package dev.skm4.peek;

import com.electronwill.nightconfig.core.CommentedConfig;
import dev.skm4.peek.Board.Tile;
import net.minecraft.SharedConstants;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The real PeekServer with players made of cardboard: who gets which board, when it goes away again, and how often a slider is told in a crowd: bash tools/check.sh */
public class ServerCheck {
    static int bad, ids;

    static void is(String what, Object got, Object want) {
        boolean ok = String.valueOf(got).equals(String.valueOf(want));
        if (!ok) bad++;
        System.out.println((ok ? "ok     " : "WRONG  ") + what + (ok ? "" : ": " + got + " instead of " + want));
    }

    /** Only what PeekServer asks for. */
    static final class Doll extends ServerPlayer {
        UUID uuid;
        int number;
        double x;
        boolean alive, invisible;
        Doll() { super(null, null, null, null); }
        @Override public UUID getUUID() { return uuid; }
        @Override public int getId() { return number; }
        @Override public boolean hasDisconnected() { return false; }
        @Override public boolean isAlive() { return alive; }
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isInvisible() { return invisible; }
        @Override public ServerLevel serverLevel() { return null; }
        @Override public net.minecraft.world.level.Level level() { return null; }
        @Override public double distanceToSqr(Entity o) { return (x - ((Doll) o).x) * (x - ((Doll) o).x); }
        @Override public boolean equals(Object o) { return this == o; }
        @Override public int hashCode() { return number; }
        List<CustomPacketPayload> mail() { return ((Post) connection).mail; }
    }

    static final class Post extends ServerGamePacketListenerImpl {
        List<CustomPacketPayload> mail;
        boolean old;
        Post() { super(null, null, null, null); }
        @Override public boolean hasChannel(CustomPacketPayload.Type<?> type) { return !old || type != Net.BoardOf.TYPE && type != Net.Touch.TYPE; }
        @Override public void send(CustomPacketPayload p) { mail.add(p); }
    }

    @SuppressWarnings("unchecked")
    static <T> T raw(Class<T> c) throws Exception {
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (T) ((sun.misc.Unsafe) f.get(null)).allocateInstance(c);
    }

    static Doll doll(double x) throws Exception {
        Doll d = raw(Doll.class);
        d.number = ++ids;
        d.uuid = new UUID(7, ids);
        d.x = x;
        d.alive = true;
        Post p = raw(Post.class);
        p.mail = new ArrayList<>();
        d.connection = p;
        PeekServer.wishes(d, new Net.Wishes((byte) 2, true, true));
        return d;
    }

    static void sees(Doll seer, Doll target) {
        PeekServer.appeared(new PlayerEvent.StartTracking(seer, target));
    }

    static int now;

    static void ticks(int n) {
        for (int i = 0; i < n; i++, now++) PeekServer.tick(new ServerTickEvent.Post(() -> true, null));
    }

    static <T> List<T> mail(Doll d, Class<T> kind) {
        return d.mail().stream().filter(kind::isInstance).map(kind::cast).toList();
    }

    static Board last(Doll d) {
        List<Net.BoardOf> l = mail(d, Net.BoardOf.class);
        return l.isEmpty() ? null : l.getLast().board();
    }

    static Words w(String key, String... args) {
        return new Words(key, List.of(args));
    }

    static Board video(int chunks) {
        return new Board(Kind.SETTINGS, w("options.videoTitle"), 2, List.of(Tile.slider(w("options.renderDistance"), w("options.chunks", "" + chunks), chunks / 32.0), Tile.button(w("gui.done"), null)), 0, null);
    }

    static Net.MyTouch touch(int at, int fill, int chunks, int clicks) {
        return new Net.MyTouch((byte) at, (byte) fill, chunks < 0 ? null : w("options.chunks", "" + chunks), (byte) clicks);
    }

    public static void main(String[] args) throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        var mods = net.neoforged.fml.ModList.of(List.of(), List.of());
        var index = mods.getClass().getDeclaredField("indexedMods");
        index.setAccessible(true);
        index.set(mods, java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        CommentedConfig rules = CommentedConfig.inMemory();
        PeekRules.SPEC.correct(rules);
        var loaded = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructors()[0];
        loaded.setAccessible(true);
        PeekRules.SPEC.acceptConfig((IConfigSpec.ILoadedConfig) loaded.newInstance(rules, null, null));

        Doll ali = doll(0), siti = doll(5), far = doll(40), old = doll(3);
        ((Post) old.connection).old = true;
        for (Doll d : List.of(siti, far, old)) sees(d, ali);
        ticks(12);
        is("his game is told that somebody looks on", mail(ali, Net.Watched.class).getLast().watched(), true);
        PeekServer.board(ali, new Net.MyBoard(video(8)));
        ticks(1);
        is("who stands near has the board", last(siti) != null && last(siti).same(video(8)), true);
        is("and the count of clicks with it", mail(siti, Net.Touch.class).size(), 1);
        is("who stands far away has not", far.mail().size(), 0);
        is("an older game is sent nothing it does not know", old.mail().size(), 0);

        siti.mail().clear();
        PeekServer.touch(ali, touch(0, 200, 25, 1));
        PeekServer.touch(ali, touch(0, 210, 26, 1));
        ticks(4);
        is("two touches at once: only the newest", mail(siti, Net.Touch.class).size() + " " + mail(siti, Net.Touch.class).getLast().value(), "1 " + w("options.chunks", "26"));
        Doll late = doll(6);
        sees(late, ali);
        ticks(12);
        is("whoever comes later sees it as it is by now", last(late).pointed().value() + " " + last(late).pointed().fill(), w("options.chunks", "26") + " 210");
        PeekServer.touch(ali, touch(9, 1, 5, 2));
        PeekServer.touch(ali, touch(1, 0, -1, 2));
        ticks(4);
        is("a touch for something that is gone, then a good one", mail(siti, Net.Touch.class).getLast().at(), 1);

        siti.x = 60;
        ticks(12);
        is("who walks away loses it", last(siti), null);
        siti.x = 5;
        ticks(12);
        is("and has it again when they come back", last(siti) != null, true);
        ali.invisible = true;
        ticks(12);
        is("an invisible player shows nothing", last(siti), null);
        ali.invisible = false;
        ticks(12);
        PeekServer.wishes(siti, new Net.Wishes((byte) 2, false, true));
        ticks(12);
        is("who switched holograms off has none", last(siti), null);
        PeekServer.wishes(siti, new Net.Wishes((byte) 2, true, true));
        ticks(12);
        is("and on again", last(siti) != null, true);

        PeekServer.wishes(ali, new Net.Wishes((byte) 1, true, true));
        is("shares only what he does: gone at once", last(siti), null);
        PeekServer.board(ali, new Net.MyBoard(video(4)));
        ticks(12);
        is("and no new one is taken", last(siti), null);
        PeekServer.wishes(ali, new Net.Wishes((byte) 2, true, true));
        PeekServer.board(ali, new Net.MyBoard(video(5)));
        ticks(12);
        is("shares everything again", last(siti).same(video(5)), true);
        PeekServer.board(ali, new Net.MyBoard(null));
        is("the window is closed", last(siti), null);
        siti.mail().clear();
        PeekServer.touch(ali, touch(0, 1, 5, 9));
        ticks(12);
        is("a touch after that means nothing", siti.mail().size(), 0);

        PeekServer.board(ali, new Net.MyBoard(video(6)));
        ticks(12);
        ali.alive = false;
        ticks(12);
        is("whoever dies shows nothing", last(siti), null);
        ali.alive = true;
        ticks(12);
        is("and it does not come back by itself", last(siti), null);
        PeekServer.board(ali, new Net.MyBoard(video(7)));
        ticks(12);
        PeekServer.travelled(new PlayerEvent.PlayerChangedDimensionEvent(ali, null, null));
        is("whoever goes to another world neither", last(siti), null);
        PeekServer.board(ali, new Net.MyBoard(new Board(Kind.BLOCKED, null, 1, List.of(), -1, null)));
        ticks(12);
        is("a board of something private is not taken", last(siti), null);
        PeekServer.board(ali, new Net.MyBoard(video(7)));
        ticks(12);
        PeekServer.left(new PlayerEvent.PlayerLoggedOutEvent(ali));
        is("whoever leaves is gone", last(siti), null);

        // Somebody with a changed game: a new board every tick for ten seconds
        Doll wild = doll(0);
        sees(siti, wild);
        ticks(12);
        siti.mail().clear();
        for (int i = 0; i < 200; i++) {
            PeekServer.board(wild, new Net.MyBoard(video(i % 30 + 1)));
            ticks(1);
        }
        ticks(20);
        int many = mail(siti, Net.BoardOf.class).size();
        is("a flood of boards becomes " + many + " in ten seconds, and the last one is right", many <= 60 && last(siti).same(video(20)), true);

        // One player pulls at a slider for a minute, the others look on
        for (int onlookers : new int[]{8, 16, 29}) {
            Doll star = doll(1000 * onlookers);
            List<Doll> crowd = new ArrayList<>();
            for (int i = 0; i < onlookers; i++) {
                Doll d = doll(1000 * onlookers + 3);
                crowd.add(d);
                sees(d, star);
            }
            ticks(12);
            PeekServer.board(star, new Net.MyBoard(video(2)));
            ticks(12);
            for (Doll d : crowd) d.mail().clear();
            for (int i = 0; i < 300; i++) {
                PeekServer.touch(star, touch(0, i % 256, i % 31 + 2, 0));
                ticks(4);
            }
            ticks(8);
            int all = crowd.stream().mapToInt(d -> d.mail().size()).sum();
            boolean right = crowd.stream().allMatch(d -> mail(d, Net.Touch.class).getLast().fill() == (byte) (299 % 256));
            is(String.format("%d onlookers: %.1f a second to each, %.0f in all, and everybody has the last one", onlookers, all / 60.0 / onlookers, all / 60.0), right, true);
        }
        if (bad > 0) System.exit(1);
    }
}
