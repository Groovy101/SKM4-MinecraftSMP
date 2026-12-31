package dev.skm4.flow;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Whoever joins is in the world long before their own game has loaded it, on a slow connection a minute or more. The others see them, and read that they have joined, only when their own
 * entrance begins to play: their game says so (Own), the server passes it on (Door), and the others wait for it (Others). The messages are in Comers.
 * Nothing of Minecraft in here, so that whole logins can be played against it (skm4intro/tools/timelines.sh).
 */
public final class Comer {
    private Comer() {}

    /** In the game of whoever joins: when do they stand there? */
    public static final class Own {
        /** Without an entrance (switched off, skipped, hurt on the way) they are there after so many ticks in which nothing is in front of the world any more. */
        static final int STILL = 10;
        private boolean said;
        private int still;

        /** A new login. */
        public void reset() { said = false; still = 0; }

        /**
         * Once per tick. True exactly once in a login. builds: the own figure is forming. coming: the entrance runs or is still to come. spectator: also everybody who has not typed their
         * password yet. covered: a screen or a reload is in front.
         */
        public boolean tick(boolean builds, boolean coming, boolean spectator, boolean covered) {
            if (said) return false;
            still = coming || spectator || covered ? 0 : still + 1;
            return said = builds && !spectator || still >= STILL;
        }
    }

    /** On the server, one for each player whose game will say when they stand there. It comes once per login. Times are milliseconds. */
    public static final class Door {
        /**
         * Nobody stays unseen for longer than this, whatever their game says or doesn't say: the film for somebody new takes two and a half minutes, and some leave "Click to play" standing.
         * The time in which they type their password doesn't count.
         */
        static final long MOST = 600_000;
        /** Whoever goes so far is in the game. Water can carry somebody a little. */
        private static final double GOES = 6;
        /** Nobody walks so far in one tick: the server has put them somewhere else. A changed game could jump like that by itself, so it only counts a few times. */
        private static final double PUT = 10;
        private static final int PUTS = 3;
        /** So many ticks to find out that a spectator is a real one, and not somebody who still has to type a password. */
        private static final int WATCHES = 100;

        private double x, z, lastX, lastZ;
        private long until;
        private int puts, watches;

        public Door(long now, double x, double z) { begin(now, x, z); }

        private void begin(long now, double x, double z) {
            until = now + MOST;
            this.x = lastX = x;
            this.z = lastZ = z;
            puts = PUTS;
            watches = 0;
        }

        /** Once per tick. True: from now on everybody may see them. blind: they still have to type their password. */
        public boolean over(long now, double x, double z, boolean spectator, boolean blind) {
            if (blind) { begin(now, x, z); return false; }
            if (puts > 0 && Math.hypot(x - lastX, z - lastZ) > PUT) { puts--; this.x = x; this.z = z; }
            lastX = x;
            lastZ = z;
            watches = spectator ? watches + 1 : 0;
            return now > until || watches > WATCHES || Math.hypot(x - this.x, z - this.z) > GOES;
        }
    }

    /** In the games of all the others: who is on the server already, but not to be seen yet. */
    public static final class Others {
        /**
         * A newcomer the server has said nothing about counts as not there yet for so many ticks. Its word comes right behind the player, but on a bad connection "right behind" can be seconds.
         */
        public static final int UNSAID = 600;
        /** A skin that is changed takes a player off the list and puts them back. So long what the server said about them still holds. */
        private static final int BACK = 100;
        private final Map<UUID, Boolean> told = new HashMap<>();
        private final Set<UUID> freed = new HashSet<>();
        /** Who was here and left, and in which tick. */
        private final Map<UUID, Long> lately = new HashMap<>();

        public void clear() { told.clear(); freed.clear(); lately.clear(); }

        /** The server's word. */
        public void told(UUID who, boolean here) {
            Boolean before = told.put(who, here);
            lately.remove(who);
            if (!here) freed.remove(who); else if (Boolean.FALSE.equals(before)) freed.add(who);
        }

        /** now: in ticks. since: the tick in which they turned up in the list of players, or below 0 when they were in it before. speaks: this server says when somebody is there. */
        public boolean waits(UUID who, long now, long since, boolean speaks) {
            Boolean here = told.get(who);
            // Until freed() has been asked their figure has not begun, and the game may draw a picture in between: they would flash up whole.
            if (here != null) return !here || freed.contains(who);
            Long left = lately.get(who);
            return speaks && since >= 0 && now - since < UNSAID && (left == null || since - left > BACK);
        }

        /** Everybody the server has said that about, and not yet taken back. */
        public Set<UUID> waiting() {
            Set<UUID> all = new HashSet<>();
            told.forEach((who, here) -> { if (!here) all.add(who); });
            return all;
        }

        /** Who has come in since the last time this was asked. */
        public Set<UUID> freed() {
            if (freed.isEmpty()) return Set.of();
            Set<UUID> now = Set.copyOf(freed);
            freed.clear();
            return now;
        }

        /** Not on the server any more. */
        public void left(UUID who, long now) {
            lately.values().removeIf(t -> now - t > BACK);
            if (!Boolean.FALSE.equals(told.remove(who))) lately.put(who, now);
            freed.remove(who);
        }
    }
}
