import dev.skm4.flow.Calm;
import dev.skm4.flow.Comer;
import dev.skm4.flow.Flight;
import dev.skm4.flow.Sight;
import dev.skm4.intro.Shelter;
import dev.skm4.intro.client.Latch;
import dev.skm4.intro.client.Secret;
import dev.skm4.intro.client.Threshold;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * Whole logins, played without the game. The network, the pictures and the player are made up here; what decides is the real code: Calm, Flight, Latch, Threshold, Shelter, Comer.
 * What is around them (Arrival.tick, Arrival.stands, PlayCard.tick, Doorway.tick, Comers.tick) is written down here once more in short, so a change there has to be made here too.
 * With GAP nobody asks Threshold, as in skm4intro 1.2.3: then the bare world is there before the card for the password.
 * With OLD the rules of skm4flow 1.5.1 and skm4intro 1.2.1 are played instead: those have to fail on slow logins, or this test would prove nothing.
 */
public class Timelines {
    enum Rules { NEW, GAP, OLD }

    /** One login. Times in seconds since the game got the first word of the world. */
    static class Login {
        final String name;
        /** When something that the server sends at time t is worked through in the player's game. */
        DoubleUnaryOperator arrives = t -> t + 0.05;
        /** The word (new or not) is sent, and the land begins to be sent. */
        double word = 0.3, landFrom = 0.5, landTo = 2.5;
        /** From the moment a piece of land has come until the game can draw it. */
        double drawn = 0.15;
        /** How long a picture takes at this time. */
        DoubleUnaryOperator picture = t -> 1 / 60.0;
        /** Seconds after the card asks until the player clicks. Password: the server asks for one, and it is right after so many seconds. */
        double click = 1.5, password = -1;
        /** When the server asks for the password on the card. It does that before it sends any land. */
        double door = Double.NaN;
        /** asks: this server knows the card for the password. If not, or if the request never comes (door = NEVER), it is typed in the chat. */
        boolean asks = true;
        /** The server puts the player into another dimension at this time, and all the land comes anew. */
        double respawn = -1;
        boolean card = true, film, speaks = true, flow = true;

        double door() { return Double.isNaN(door) ? word + 0.1 : door; }

        boolean chat() { return password >= 0 && (!asks || door() >= NEVER); }

        /** When this piece of land is sent, 0 to 8. */
        double piece(int i, boolean moved) {
            double from = moved ? respawn + 0.2 : landFrom;
            return (password >= 0 && asks && door() < NEVER ? Math.max(from, door() + 0.05) : from) + (landTo - landFrom) * i / 8.0;
        }
        /** The player looks at something else from, to. A pause menu, or a window in the background. */
        double awayFrom = -1, awayTo = -1;
        double cut = -1, screenAt = -1;
        double landMost = 1;
        /** The render distance, how high the land or a roof lies above the player, and the same at one corner. */
        int chunks = 10;
        double top = 0, corner = Double.NaN;
        /** What the window system told the game last, what it says when asked, and when the mouse moved over the window. */
        boolean told = true, focused = true;
        /** The game opens its pause menu in a window at the back, if no other screen is there. That is how it comes. */
        boolean pauses = true;
        double[] mouse = {};

        double moved(double now) {
            double last = -100;
            for (double m : mouse) if (m <= now) last = m;
            return last;
        }

        /** What has to come out. */
        double latest = 60;
        /** So many seconds after the click the camera has to go down, at least and at most. */
        double atLeast = 0, atMost = 1e9;
        boolean flies = true;
        /** For a password in the chat: by then the chat has to be there. */
        double chatBy = 5;
        /** What has to stand in the log. */
        String says;

        Login(String name) { this.name = name; }
    }

    static final double NEVER = 1e6;

    static class Seen {
        /** So many seconds the bare world was on the screen before the player had clicked, and since when the chat can be used. */
        double bare, chatAt = -1;
        /** When the loading picture had gone although the request for the password was still to come. */
        double early = -1;
        double loadingGone = -1, cardAsks = -1, clicked = -1, begun = -1, down = -1, over = -1, landAtDown, waitedAtDown, jump, cardAt = -1, end;
        int flights, pictures, sky, glide, face, enter, order;
        double silentAtDown, calmAtDown, safeUntil = -1, harm = -1;
        /** When the figure begins to form, when the player's game says that they stand there, and when the server lets the others see them without that word. */
        double forms = -1, stands = -1, given = -1;
        int said;
        boolean leftovers;
        String log = "";
        List<String> wrong = new ArrayList<>();
    }

    static Seen play(Login l, boolean old) { return play(l, old ? Rules.OLD : Rules.NEW); }

    static Seen play(Login l, Rules rules) {
        boolean old = rules == Rules.OLD;
        Seen s = new Seen();
        Calm calm = new Calm();
        Flight flight = new Flight();
        Flight.Stride stride = new Flight.Stride();
        Latch latch = new Latch();
        Threshold threshold = new Threshold();
        /** The picture on the screen shows the world, and nothing lies over it. */
        boolean bare = false, moved = false;
        double loadingSince = 0;
        Shelter shelter = new Shelter(true);
        Comer.Own herald = new Comer.Own();
        Comer.Door seenBy = new Comer.Door(0, 0, 0);
        double came = -1, lastClock = 0, hiccup = -9;
        double now = 0, residual = 0, screenSince = 0, drawn = 0, viewed = -1, lastPicture = 0, oldSky = 0, oldClick = -1, cardAsks = -1, asksDoor = -1;
        boolean loading = true, pending = l.flow, leaving = false, word = false, blind = false, spectator = false, oldCard = false, oldCardUsed = false, needsWord = l.password >= 0, door = false, told = false, sentLanded = false, owes = false, flowBlind = false, filmOn = false;
        double filmFrom = -1;
        // As in Arrival: it stays as it is until the next tick, also over pictures without one.
        boolean moving = true;
        int steps = 0, clocks = 0, settled = 0;
        Flight.Phase last = null;
        calm.reset(0);
        latch.begin(0, l.speaks && !old);
        threshold.begin(0, l.speaks && l.asks && rules == Rules.NEW);
        // The server lets the player into its world a moment before the first word of it arrives.
        if (!old && l.speaks) shelter.joins(0, 0, 0);
        double oldShelterUntil = -1;
        while (now < 420) {
            double took = l.picture.applyAsDouble(now);
            now += took;
            // While the game hangs, the last picture stays.
            if (bare) s.bare += took;
            double t = now;
            if (took > 0.25) hiccup = now;
            // --- what the server has sent, in one go, as the game does it
            if (l.speaks && !word && now >= l.arrives.applyAsDouble(l.word)) {
                word = true;
                if (needsWord) { spectator = true; blind = true; }
                if (l.film) { filmOn = true; if (!old) latch.word(false, false); }
                else if (!old) latch.word(l.card, s.cardAt >= 0);
                else if (l.card) oldCard = true;
            }
            if (needsWord && word && !door && l.asks && now >= l.arrives.applyAsDouble(l.door())) { door = true; threshold.clear(); if (!old && latch.clicked()) latch.back(); }
            if (l.respawn >= 0 && !moved && now >= l.arrives.applyAsDouble(l.respawn)) { moved = loading = true; loadingSince = now; calm.moved(now); }
            while (l.arrives.applyAsDouble(clocks + 0.4) <= now) { calm.clock(now, 20L * clocks + 8); clocks++; lastClock = now; }
            // really: what one would see. got: what the game's answers make of it.
            boolean inside = Sight.inside(l.chunks, l.top);
            int got = 0, really = 0, most = (int) Math.round(l.landMost * 9);
            for (int i = 0; i < 9; i++) {
                double at = l.arrives.applyAsDouble(l.piece(i, moved));
                // What the game says about land that has not come: nothing in it, so the highest block lies below the world.
                boolean known = now >= at, empty = !known, built = i < most && now >= at + l.drawn;
                double top = i == 8 && !Double.isNaN(l.corner) ? l.corner : l.top;
                // The game draws only what the camera behind the card sees: the top of the land if it is below that camera, and in a cave what is around the player.
                boolean sees = top + 3 < Math.min(110, l.chunks * 10), own = inside && i == 0;
                if (old || !own) built &= sees;
                if (own ? built : known && (built || !sees)) really++;
                if (old ? built : Calm.seen(known, empty, built, inside || known && Sight.above(l.chunks, top), i == 0)) got++;
            }
            double land = got / 9.0;
            double under = l.arrives.applyAsDouble(l.piece(0, moved));
            boolean ground = now >= under, stands = ground && most > 0 && now >= under + l.drawn, active = l.told || l.focused, menu = l.pauses && !active && !loading && latch.at() == Latch.At.NONE && !leaving,
                    gone = now >= l.awayFrom && now < l.awayTo || !old && menu, looks = old || Calm.looks(active, l.focused, now - l.moved(now), l.pauses), away = gone || !looks;
            // --- cut off
            if (l.cut >= 0 && now >= l.cut) {
                flight.stop(); latch.clear(); shelter.acts(); pending = false;
                s.leftovers = flight.phase() != null || latch.at() != Latch.At.NONE;
                s.end = now;
                return s;
            }
            // --- ticks
            residual += took / 0.05;
            int ticks = Math.min(10, (int) residual);
            residual -= (int) residual;
            for (int k = 0; k < ticks; k++) {
                moving = old ? true : stride.step(now);
                // the loading screen: the land under the player, a spectator, or the game's own 30 seconds. SKM4 Flow 1.5.2 doesn't let those pass.
                if (loading) {
                    boolean ready = stands || spectator;
                    if (ground && came < 0) came = now;
                    if ((ready || now - loadingSince > 30 && (old || !pending || now > 120 || came >= 0 && now - came > 5)) && !threshold.keeps(now, spectator)) { loading = false; s.loadingGone = now; }
                }
                threshold.tick(loading, spectator, ground);
                if (loading) continue;
                // Flow first, as in the game
                boolean holds = old ? oldCard && !spectator || filmOn : !leaving && (latch.at() != Latch.At.NONE || door && needsWord) && !spectator || filmOn;
                if (!holds) {
                    if (pending) { pending = false; flight.begin(); if (!spectator) { s.flights++; s.begun = now; oldSky = 0; } }
                    else if (flowBlind && !spectator && flight.phase() == null) { flowBlind = false; flight.begin(); s.flights++; s.begun = now; oldSky = 0; }
                    else if (flight.phase() != null) {
                        if (spectator) { flight.stop(); flowBlind = true; calm.again(); }
                        else {
                            boolean sky = flight.phase() == Flight.Phase.SKY, ready;
                            if (old) { oldSky++; ready = sky && (land >= 1 || oldSky >= 160); moving = ++steps <= 5; }
                            else ready = sky && calm.there(now, (float) land, looks, !gone);
                            if (moving) switch (flight.step(ready)) {
                                case LEAVE -> { flight.glide(); s.down = now; s.landAtDown = really / 9.0; s.silentAtDown = now - lastClock; s.calmAtDown = now - hiccup; s.log = calm.toString(); }
                                case BUILD -> s.forms = now;
                                case OPEN -> flight.enter();
                                case OVER -> { flight.stop(); s.over = now; }
                                default -> {}
                            }
                        }
                    }
                }
                // then the film (made up: it asks for a click, and takes ten seconds)
                if (filmOn) {
                    if (filmFrom < 0 && land > 0.75 && !spectator && latch.at() == Latch.At.NONE) filmFrom = now;
                    if (filmFrom >= 0 && now - filmFrom > 10) { filmOn = false; s.clicked = now; }
                }
                // then the card
                if (old) {
                    if (oldCard && !spectator) {
                        if (s.cardAt < 0) s.cardAt = now;
                        if (cardAsks < 0) cardAsks = s.cardAsks = now + 1;
                        if (oldClick < 0 && !needsWord && now > cardAsks + l.click) { oldClick = now; s.clicked = now; oldShelterUntil = now + 12; }
                        if (oldClick >= 0 && now - oldClick > 0.45) oldCard = false;
                    }
                } else if (leaving) { leaving = false; latch.clear(); }
                else {
                    Latch.At before = latch.at();
                    if (before != Latch.At.NONE && s.cardAt < 0) s.cardAt = now;
                    if (before != Latch.At.NONE && !(spectator && before != Latch.At.WORD) && !threshold.due(spectator)) {
                        if (latch.tick(now, !gone, ground, () -> calm.there(t, (float) land, looks, !gone))) { leaving = true; owes = told; }
                        if (latch.at() == Latch.At.ASKS && !spectator) {
                            if (!told) { told = true; shelter.card(0, 0); }
                            if (++settled >= 20 && cardAsks < 0) cardAsks = s.cardAsks = now;
                            if (cardAsks >= 0 && now > cardAsks + l.click && latch.click()) s.clicked = now;
                        }
                        if (before == Latch.At.WORD && latch.clicked()) s.clicked = now;
                    }
                }
                // the password
                if (needsWord && door) {
                    if (asksDoor < 0) asksDoor = now;
                    if (now > asksDoor + l.password) {
                        needsWord = false; spectator = blind = false;
                        s.clicked = now;
                        if (old) { oldClick = now + 0.24; oldShelterUntil = now + 12; } else { latch.password(l.film); told = !l.film; shelter.joins(ms(now), 0, 0); shelter.card(0, 0); }
                    }
                }
                // or in the chat, as soon as one can see it
                if (needsWord && l.chat() && s.chatAt >= 0 && now > s.chatAt + l.password) { needsWord = spectator = blind = false; if (!old) { shelter.joins(ms(now), 0, 0); if (latch.at() == Latch.At.NONE) s.clicked = now; } }
                if (!old && !sentLanded && !leaving && latch.at() == Latch.At.NONE && !pending && !flowBlind && flight.phase() == null && !filmOn && !spectator) { sentLanded = true; shelter.landed(ms(now), 0, 0); }
                if (!old && owes && !leaving && latch.at() == Latch.At.NONE && !pending && flight.phase() != Flight.Phase.SKY) { owes = false; shelter.enters(ms(now), 0, 0); }
                shelter.tick(ms(now), 0, 0);
                boolean front = latch.at() != Latch.At.NONE || leaving || door && needsWord || threshold.due(spectator) || filmOn || gone;
                if (herald.tick(flight.phase() != null && s.forms >= 0, pending || flight.phase() != null || flowBlind, spectator, front)) { s.said++; s.stands = now; }
                if (s.stands < 0 && s.given < 0 && seenBy.over(ms(now), 0, 0, spectator, spectator && blind)) s.given = now;
            }
            // --- the picture
            if (!old && latch.clicked()) latch.picture(Math.min(0.1, now - drawn));
            drawn = now;
            steps = 0;
            Flight.Phase p = flight.phase();
            boolean covered = old ? oldCard && !spectator : latch.at() != Latch.At.NONE && !leaving;
            // As in PlayCard and Intro: what lies over the world. The film ends in a flash of light, which is gone after a second.
            boolean needs = door && needsWord, card = (leaving || latch.at() != Latch.At.NONE) && !spectator || needs || threshold.due(spectator);
            bare = !old && !loading && !card && !gone && (spectator || !filmOn && !(l.film && s.clicked >= 0 && now - s.clicked < 0.9)) && (p == null || spectator) && s.over < 0 && (l.flow || s.clicked < 0);
            if (bare && s.chatAt < 0) s.chatAt = now;
            if (!loading && s.early < 0 && now < 120 && threshold.due(spectator)) s.early = now;
            if (p != null && !spectator) {
                if (last != null && p.ordinal() < last.ordinal()) s.order++;
                double view = flight.all() + (moving ? residual : 1);
                if (p != Flight.Phase.SKY || last != null) { double j = viewed < 0 ? 0 : view - viewed; if (p != Flight.Phase.SKY) s.jump = Math.max(s.jump, j); if (j < -1e-6) s.wrong.add("the picture went back by " + j); }
                viewed = view;
                if (covered) s.wrong.add("part of it played behind the card");
                switch (p) { case SKY -> s.sky++; case GLIDE -> s.glide++; case FACE -> s.face++; case ENTER -> s.enter++; }
                last = p;
            } else { viewed = -1; last = null; }
            // --- from harm: from the first moment until the player can act
            boolean safe = old ? oldCard || now < oldShelterUntil : shelter.safe();
            boolean acts = s.over >= 0;
            if (!safe && !acts && !spectator && s.harm < 0 && l.speaks) s.harm = now;
            if (acts && safe) s.safeUntil = now;
            calm.picture(now);
            stride.picture(now);
            if (s.over >= 0 && now > s.over + 8) break;
            if (!l.flow && s.clicked >= 0 && now > s.clicked + 40) break;
        }
        s.end = now;
        return s;
    }

    static long ms(double s) { return (long) (s * 1000); }

    /** What the others see of it: nothing before the player's own entrance, and then at once. */
    static void others(Login l, Seen s) {
        if (l.cut >= 0) { if (s.stands >= 0 && s.forms < 0) s.wrong.add("the others saw somebody who never came in"); return; }
        if (s.said > 1) s.wrong.add("the others were told " + s.said + " times");
        if (s.given >= 0) s.wrong.add(String.format("the server showed the player to the others at %.1f s, without their game's word", s.given));
        if (l.flow && !l.flies) { if (s.stands >= 0) s.wrong.add("the others see somebody whose entrance has not begun"); return; }
        if (s.stands < 0) { s.wrong.add("the others never get to see the player"); return; }
        if (l.speaks && s.stands < s.clicked) s.wrong.add(String.format("the others saw the player %.1f s before the click", s.clicked - s.stands));
        if (l.flow ? Math.abs(s.stands - s.forms) > 0.11 : s.stands - Math.max(s.clicked, s.loadingGone) > 3) s.wrong.add(String.format("the others see it %.1f s apart from the player", l.flow ? s.stands - s.forms : s.stands - s.clicked));
    }

    static void judge(Login l, Seen s) {
        if (l.chat()) {
            // Nothing may lie in front of the chat for ever: there the password is typed.
            if (s.chatAt < 0 || s.chatAt > l.chatBy) s.wrong.add(s.chatAt < 0 ? "the chat for the password is never there" : String.format("the chat for the password is there only after %.0f s", s.chatAt));
        } else if (s.bare > 0) s.wrong.add(String.format("the bare world was there for %.1f s", s.bare));
        if (s.early >= 0) s.wrong.add(String.format("the loading picture went at %.1f s, before the request for the password", s.early));
        if (!l.flow) {
            if (s.flights > 0) s.wrong.add("there should be no entrance");
            if (l.speaks && l.card && (s.cardAsks < l.arrives.applyAsDouble(l.word) || s.clicked < s.cardAsks)) s.wrong.add("no click to play");
            return;
        }
        if (l.cut >= 0) { if (s.leftovers) s.wrong.add("something is left after the connection was cut"); return; }
        if (l.says != null && !s.log.matches(".*" + l.says + ".*")) s.wrong.add("the log says: " + s.log);
        if (!l.flies) {
            if (s.flights > 0) s.wrong.add("it began although nobody was looking");
            if (s.clicked < 0) s.wrong.add("no click to play");
            return;
        }
        if (s.flights != 1) s.wrong.add("the entrance played " + s.flights + " times");
        if (s.over < 0) { s.wrong.add("it never came to its end"); return; }
        if (l.speaks && (l.card || l.film || l.password >= 0) && (s.clicked < 0 || s.begun < s.clicked)) s.wrong.add(s.clicked < 0 ? "all of it played before the click" : String.format("it began %.1f s before the click", s.clicked - s.begun));
        if (s.landAtDown < 0.6 && s.down - Math.max(s.clicked, s.loadingGone) < 29) s.wrong.add(String.format("down with %.0f percent of the land", s.landAtDown * 100));
        if (s.silentAtDown > 5 && s.down - Math.max(s.clicked, s.loadingGone) < Calm.UNEVEN - 0.5) s.wrong.add(String.format("down while the server has been silent for %.0f s", s.silentAtDown));
        double waited = s.down - Math.max(s.clicked, s.loadingGone);
        if (waited < l.atLeast || waited > l.atMost) s.wrong.add(String.format("down %.1f s after the click", waited));
        if (s.calmAtDown < 0.5 && waited < 5) s.wrong.add(String.format("down only %.2f s after a hiccup", s.calmAtDown));
        boolean clicks = l.speaks && l.card && !l.film && l.password < 0;
        if (clicks && l.word < 1e5 && s.cardAsks < 0) s.wrong.add("no click to play");
        // The card is there to wait behind. In the sky one only waits for what comes up at the last moment.
        if (clicks && s.down - s.begun > 2 && l.awayFrom < 0 && !l.name.startsWith("hiccup") && !l.name.startsWith("stutter")) s.wrong.add(String.format("%.0f s in the sky instead of on the card", s.down - s.begun));
        if (s.order > 0) s.wrong.add("phases out of order");
        if (s.jump > 4.3) s.wrong.add(String.format("a jump of %.1f ticks between two pictures", s.jump));
        if (Math.min(s.glide, Math.min(s.face, s.enter)) < 3) s.wrong.add("hardly a picture of it: " + s.glide + "/" + s.face + "/" + s.enter);
        if (s.over > l.latest) s.wrong.add(String.format("over only after %.0f s", s.over));
        if (s.harm >= 0) s.wrong.add(String.format("could be hurt at %.1f s", s.harm));
        if (s.safeUntil > s.over + 4) s.wrong.add("safe for too long afterwards");
    }

    static Login login(String name, java.util.function.Consumer<Login> how) { Login l = new Login(name); how.accept(l); return l; }

    /** Everything sent before "until" comes only then, all at once, and what follows is late by "behind" and catches up over ten seconds. */
    static DoubleUnaryOperator slow(double until, double behind) { return t -> Math.max(until, t + Math.max(0.05, behind - Math.max(0, t + behind - until) * behind / 10)); }

    static final DoubleUnaryOperator PAIRS = t -> Math.ceil(t / 2) * 2 + 0.05;

    /** A picture that takes so long at this time. */
    static DoubleUnaryOperator hang(double at, double seconds) { return t -> t < at && t + 1 / 60.0 >= at ? seconds : 1 / 60.0; }

    public static void main(String[] a) {
        List<Login> all = new ArrayList<>();
        all.add(login("normal", l -> l.latest = 14));
        all.add(login("the real one of 28 Dec 22:29: word after 33 s", l -> { l.arrives = slow(33, 30); l.latest = 65; }));
        all.add(login("the real one of 28 Dec 22:28: word after 56 s", l -> { l.arrives = slow(56, 50); l.latest = 90; }));
        all.add(login("slow server: 5 ticks a second", l -> { l.arrives = t -> t * 4 + 0.1; l.landTo = 4; l.latest = 45; }));
        all.add(login("the server hangs for 12 s after the click", l -> { l.arrives = t -> t < 3.4 ? t + 0.05 : Math.max(t + 0.05, 16); l.landTo = 5; l.latest = 32; }));
        all.add(login("the server hangs for 12 s, all the land is there", l -> { l.click = 6; l.arrives = t -> t < 2.6 ? t + 0.05 : Math.max(t + 0.05, 14.6); l.latest = 25; }));
        all.add(login("the server hangs for 40 s, all the land is there", l -> { l.click = 6; l.arrives = t -> t < 2.6 ? t + 0.05 : Math.max(t + 0.05, 42); l.atLeast = 11.5; l.atMost = 13.5; l.latest = 25; }));
        // What a line that loses packets does to the clock: two of its words at once, every time.
        all.add(login("the clock always comes in pairs, the land is there", l -> { l.arrives = PAIRS; l.atLeast = 11.5; l.atMost = 13.5; l.latest = 25; }));
        all.add(login("the clock always comes in pairs, half of the land never comes", l -> { l.arrives = PAIRS; l.landMost = 0.5; l.atLeast = 29.5; l.atMost = 32; l.latest = 45; }));
        all.add(login("the clock always comes in pairs, the land after 22 s", l -> { l.arrives = PAIRS; l.landTo = 32; l.atLeast = 15; l.atMost = 25; l.latest = 40; }));
        all.add(login("the clock always comes in pairs, and the game stutters for 22 s", l -> { l.arrives = PAIRS; l.picture = t -> t < 24 && t % 1.4 < 0.02 ? 0.7 : 1 / 60.0; l.atLeast = 18; l.atMost = 25; l.latest = 40; }));
        all.add(login("the clock always comes in pairs, password", l -> { l.arrives = PAIRS; l.password = 6; l.atLeast = 11.5; l.atMost = 13.5; l.latest = 32; }));
        all.add(login("slow computer: 6 pictures a second", l -> { l.picture = t -> 0.165; l.latest = 20; }));
        all.add(login("very slow computer: 3 pictures a second", l -> { l.picture = t -> 0.33; l.latest = 45; }));
        all.add(login("late card: the land is there, the word is not", l -> { l.word = 4; l.landFrom = 0.2; l.landTo = 1; l.latest = 20; }));
        all.add(login("the word never comes", l -> { l.word = 1e6; l.landFrom = 0.5; l.latest = 25; }));
        all.add(login("land that never comes, word there", l -> { l.landMost = 0.12; l.latest = 60; }));
        all.add(login("land comes very slowly", l -> { l.landTo = 18; l.latest = 30; }));
        all.add(login("one corner of the land is never drawn", l -> { l.landMost = 8 / 9.0; l.latest = 20; }));
        all.add(login("password", l -> { l.password = 6; l.latest = 25; }));
        all.add(login("late password: asked for after 40 s, typed after 400 ticks", l -> { l.password = 20; l.arrives = slow(40, 30); l.latest = 100; }));
        all.add(login("password found after 6 minutes", l -> { l.password = 360; l.latest = 380; }));
        all.add(login("new player with the film", l -> { l.film = true; l.latest = 30; }));
        all.add(login("new player, word after 50 s", l -> { l.film = true; l.arrives = slow(50, 40); l.latest = 100; }));
        all.add(login("a server without our mods", l -> { l.speaks = false; l.latest = 14; }));
        all.add(login("without our mods, and slow", l -> { l.speaks = false; l.arrives = slow(40, 30); l.latest = 75; }));
        all.add(login("card switched off", l -> { l.card = false; l.latest = 14; }));
        all.add(login("entrance off, word after 56 s", l -> { l.flow = false; l.arrives = slow(56, 50); }));
        all.add(login("land comes 100 s after the word", l -> { l.landFrom = 100; l.landTo = 103; l.latest = 125; }));
        all.add(login("nothing comes for 140 s, then everything", l -> { l.arrives = slow(140, 130); l.latest = 170; }));
        all.add(login("the land has come but is drawn 20 s later", l -> { l.drawn = 20; l.latest = 50; }));
        all.add(login("the real one of 29 Dec: in the hall below the school", l -> { l.top = 129; l.password = 8; l.latest = 16; }));
        all.add(login("in a mine, 60 below the ground", l -> { l.top = 60; l.latest = 14; }));
        all.add(login("in a cellar, 20 below the ground", l -> { l.top = 20; l.latest = 14; }));
        all.add(login("in a house", l -> { l.top = 5; l.latest = 14; }));
        all.add(login("small render distance below a high roof", l -> { l.chunks = 4; l.top = 28; l.latest = 14; }));
        all.add(login("smallest render distance", l -> { l.chunks = 2; l.latest = 14; }));
        all.add(login("beside a mountain", l -> { l.corner = 150; l.latest = 10; }));
        all.add(login("below the ground, and the land comes slowly", l -> { l.top = 129; l.landTo = 18; l.latest = 30; }));
        all.add(login("the game was told wrong: the window is in front", l -> { l.told = false; l.latest = 14; }));
        all.add(login("window at the back without pause menu, the mouse comes over it after 12 s", l -> { l.pauses = false; l.told = l.focused = false; l.mouse = new double[] {12, 12.5}; l.latest = 20; l.says = "8\\.. s stood still because nobody looked"; }));
        all.add(login("window at the back, only the mouse comes over it", l -> { l.told = l.focused = false; l.mouse = new double[] {12, 12.5}; l.flies = false; }));
        all.add(login("window at the back, nobody comes", l -> { l.told = l.focused = false; l.flies = false; }));
        all.add(login("looks away for 60 s after the click", l -> { l.landTo = 8; l.awayFrom = 4.2; l.awayTo = 64; l.latest = 80; }));
        all.add(login("looks away for 60 s while the camera waits in the sky", l -> { l.awayFrom = 3.9; l.awayTo = 64; l.latest = 80; l.says = "60\\.. s stood still behind another screen"; }));
        int gap = all.size();
        // The server's request for the password comes behind a megabyte of advancements. How they are worked through is a hiccup of 2.4 seconds.
        all.add(login("the real one of 29 Dec 14:14: another dimension, password", l -> { l.word = 24.5; l.respawn = 23.5; l.landFrom = 23.6; l.door = 27; l.landTo = 25; l.password = 7; l.picture = hang(27, 2.4); l.latest = 48; }));
        all.add(login("the same without another dimension", l -> { l.word = 24.5; l.door = 27; l.landFrom = 24.6; l.landTo = 26; l.password = 7; l.picture = hang(27, 2.4); l.latest = 48; }));
        all.add(login("fast, but the advancements take 3 s", l -> { l.door = 0.6; l.password = 5; l.picture = hang(0.5, 3); l.latest = 20; }));
        all.add(login("password, very slow line: the request comes after 90 s", l -> { l.word = 60; l.door = 90; l.landFrom = 91; l.landTo = 100; l.password = 5; l.latest = 125; }));
        all.add(login("the request comes after 130 s", l -> { l.word = 100; l.door = 130; l.landFrom = 131; l.landTo = 133; l.password = 5; l.latest = 150; }));
        all.add(login("new player with a password, slow", l -> { l.film = true; l.word = 24.5; l.door = 27; l.landFrom = 24.6; l.landTo = 26; l.password = 7; l.picture = hang(27, 2.4); l.latest = 65; }));
        all.add(login("card switched off, password, slow", l -> { l.card = false; l.word = 24.5; l.door = 27; l.landFrom = 24.6; l.landTo = 26; l.password = 7; l.picture = hang(27, 2.4); l.latest = 48; }));
        all.add(login("put into another dimension with the password card up", l -> { l.password = 12; l.respawn = 6; l.latest = 25; }));
        all.add(login("two pieces of work of 4 s, one before and one after the request", l -> { l.word = 5; l.door = 12; l.landFrom = 5; l.landTo = 7; l.password = 5; l.picture = t -> Math.max(hang(6, 4).applyAsDouble(t), hang(12.2, 4).applyAsDouble(t)); l.latest = 35; }));
        for (double at = 0.4; at <= 12; at += 0.4) { double h = at; all.add(login("password, slow, hiccup of 5 s at " + h, l -> { l.word = 3; l.door = 7; l.landFrom = 3.1; l.landTo = 5; l.password = 5; l.picture = hang(h, 5); l.latest = 40; })); }
        for (double at = 0.4; at <= 12; at += 0.4) { double h = at; all.add(login("password, slow, another dimension at " + h, l -> { l.word = 3; l.door = 7; l.landFrom = 3.1; l.landTo = 5; l.password = 9; l.respawn = h; l.picture = hang(6.9, 2.4); l.latest = 40; })); }
        for (double at = 0.4; at <= 3.2; at += 0.4) { double h = at; all.add(login("another dimension at " + h + ", without a password", l -> { l.respawn = h; l.landTo = 1.5; l.click = 3; l.latest = 20; })); }
        int behind = all.size();
        all.add(login("the request never comes, the password is typed in the chat", l -> { l.password = 8; l.door = NEVER; l.chatBy = 2; l.latest = 25; }));
        all.add(login("the request never comes, and slow", l -> { l.password = 8; l.door = NEVER; l.arrives = slow(40, 30); l.chatBy = 45; l.latest = 100; }));
        all.add(login("neither the request nor any land", l -> { l.password = 8; l.door = NEVER; l.landFrom = 1e5; l.landTo = 1e5 + 2; l.chatBy = 142; l.latest = 200; }));
        all.add(login("a server that doesn't know the card for the password", l -> { l.password = 8; l.asks = false; l.chatBy = 1; l.latest = 25; }));
        for (double at = 1; at <= 12; at += 0.25) { double h = at; all.add(login("hiccup of 5 s at " + h, l -> { l.picture = t -> t < h && t + 1 / 60.0 >= h ? 5 : 1 / 60.0; l.latest = 25; })); }
        for (double at = 3; at <= 11; at += 0.5) { double h = at; all.add(login("stutter of 2 s (0.4 s each) at " + h, l -> { l.picture = t -> t >= h && t < h + 2 ? 0.4 : 1 / 60.0; l.latest = 30; })); }
        for (double at = 0.1; at <= 13; at += 0.3) { double h = at; all.add(login("cut off at " + h, l -> l.cut = h)); }
        for (double at = 0.5; at <= 70; at += 3.1) { double h = at; all.add(login("slow, cut off at " + h, l -> { l.arrives = slow(40, 30); l.cut = h; })); }

        int bad = 0, oldBad = 0, n = 0;
        System.out.printf("%-60s %7s %7s %7s %7s %7s %7s %6s %6s  %s%n", "login", "loaded", "card", "click", "begins", "others", "over", "land", "jump", "");
        for (Login l : all) {
            Seen s = play(l, false);
            judge(l, s);
            others(l, s);
            n++;
            if (!s.wrong.isEmpty()) bad++;
            boolean one = !l.name.contains("hiccup of") && !l.name.contains("another dimension at") && !l.name.startsWith("stutter") && !l.name.contains("cut off");
            if (one || !s.wrong.isEmpty()) print(l, s);
            if (one) { Seen o = play(l, true); judge(l, o); if (!o.wrong.isEmpty()) { oldBad++; System.out.println("      before: " + o.wrong.stream().distinct().toList()); } }
        }
        System.out.printf("%n%d logins, %d wrong. With the old rules %d of the named ones are wrong.%n", n, bad, oldBad);
        for (String w : thresholds()) { System.out.println("THRESHOLD: " + w); bad++; }
        for (String w : shelters()) { System.out.println("PROTECTION: " + w); bad++; }
        for (String w : comers()) { System.out.println("OTHERS: " + w); bad++; }
        for (String w : secrets()) { System.out.println("PASSWORDS: " + w); bad++; }
        // The two real logins have to fail with the old rules, or this test is blind.
        for (int i = 1; i <= 2; i++) { Seen o = play(all.get(i), true); judge(all.get(i), o); if (o.wrong.stream().noneMatch(w -> w.contains("before the click"))) { System.out.println("THE TEST IS BLIND: " + all.get(i).name); bad++; } }
        // Without the threshold the bare world has to be seen, wherever a password is asked for late.
        int gaps = 0;
        for (int i = gap; i < behind; i++) {
            Login l = all.get(i);
            Seen g = play(l, Rules.GAP);
            judge(l, g);
            boolean seen = g.wrong.stream().anyMatch(w -> w.contains("the bare world"));
            if (seen) gaps++;
            if (l.name.startsWith("the real one") && !seen) { System.out.println("THE TEST IS BLIND: " + l.name); bad++; }
            if (l.name.startsWith("the real one")) System.out.printf("As in 1.2.3, %s: %s%n", l.name, g.wrong);
        }
        System.out.printf("Without the threshold %d of the %d logins with a late request show the bare world.%n", gaps, behind - gap);
        System.exit(bad == 0 ? 0 : 1);
    }

    /** When the step from the loading picture to the card has to be over. */
    static List<String> thresholds() {
        List<String> wrong = new ArrayList<>();
        Threshold t = new Threshold();
        t.begin(0, true);
        for (int i = 0; i < 100; i++) t.tick(true, false, false);
        if (t.due(false)) wrong.add("holds up somebody who is no spectator");
        t.tick(false, false, true);
        if (t.due(true)) wrong.add("a card in the middle of the game, for somebody who becomes a spectator there");
        t.begin(0, true);
        for (int i = 0; i < Threshold.SURE; i++) t.tick(true, true, true);
        if (t.keeps(1, true)) wrong.add("a real spectator waits although the land is there");
        t.begin(0, true);
        for (int i = 0; i < 5000; i++) t.tick(true, true, false);
        if (!t.keeps(119, true) || t.keeps(121, true)) wrong.add("the loading picture stays for less or for more than 120 s");
        int n = 0;
        while (t.due(true) && n < 5000) { t.tick(false, true, false); n++; }
        if (n > 401) wrong.add("the flower waits for " + n + " ticks");
        t.begin(0, true); t.clear(); t.tick(true, true, false);
        if (t.due(true)) wrong.add("goes on after the request");
        t.begin(0, false);
        if (t.due(true)) wrong.add("waits for a server that never asks on the card");
        return wrong;
    }

    /** What the others get to see, and what a changed game may not do with it. */
    static List<String> comers() {
        List<String> wrong = new ArrayList<>();
        java.util.UUID a = new java.util.UUID(1, 1), b = new java.util.UUID(2, 2);
        Comer.Others o = new Comer.Others();
        // The list comes before the server's word, on a bad connection seconds before it.
        if (!o.waits(a, 100, 100, true) || !o.waits(a, 250, 100, true)) wrong.add("a newcomer flashes up before the server's word");
        if (o.waits(a, 100, 100, false)) wrong.add("on a server that never says it, a newcomer is not seen");
        if (o.waits(a, 5000, 100, true)) wrong.add("a newcomer nothing is said about is never seen");
        o.told(a, false);
        if (!o.waits(a, 90_000, 100, true) || !o.waits(a, 5, -1, false)) wrong.add("somebody who is loading is seen");
        if (!o.waiting().contains(a) || !o.freed().isEmpty()) wrong.add("the list of those who are loading is wrong");
        o.told(a, true);
        if (!o.waits(a, 101, 100, true)) wrong.add("flashes up whole before the figure begins to form");
        if (!o.freed().contains(a) || !o.freed().isEmpty() || o.waits(a, 101, 100, true)) wrong.add("the word that somebody is there gets lost, or comes twice");
        // A new skin takes them off the list for a moment.
        o.left(a, 200);
        if (o.waits(a, 212, 210, true)) wrong.add("gone for ten seconds because of a new skin");
        if (!o.waits(a, 902, 900, true)) wrong.add("back after a while, and seen before the server's word");
        // Without the mod on their side.
        o.told(b, true);
        if (o.waits(b, 100, 100, true) || !o.freed().isEmpty()) wrong.add("somebody without the mod is not seen at once");
        Comer.Door d = new Comer.Door(0, 0, 0);
        if (d.over(50, 0, 0, false, false) || d.over(100, 500, 0, false, false)) wrong.add("put into jail right after the login, and seen too early");
        if (!d.over(150, 503.5, 5.5, false, false)) wrong.add("walks about unseen");
        d = new Comer.Door(0, 0, 0);
        int jumps = 0;
        while (!d.over(50L * jumps, 15.0 * (jumps + 1), 0, false, false) && jumps < 100) jumps++;
        if (jumps > 4) wrong.add("a changed game jumps " + jumps + " times unseen");
        d = new Comer.Door(0, 0, 0);
        for (long t = 0; t < 1_200_000; t += 50) if (d.over(t, 0, 0, true, true)) { wrong.add("seen before the password was typed"); break; }
        if (d.over(1_790_000, 0, 0, false, false) || !d.over(1_801_000, 0, 0, false, false)) wrong.add("unseen for less or for more than ten minutes after the password");
        d = new Comer.Door(0, 0, 0);
        int n = 0;
        while (!d.over(50L * n, 0, 0, true, false) && n < 1000) n++;
        if (n > 110) wrong.add("a real spectator is announced only after " + n + " ticks");
        return wrong;
    }

    /** Which commands the game may not write down. */
    static List<String> secrets() {
        List<String> wrong = new ArrayList<>();
        for (String s : new String[] {"/login abc", "/LOGIN abc", "  /  Login   abc", "//login abc", "/l abc", "/register abc abc", "/reg abc abc", "/Reg abc", "/auth changepassword old new new", "/auth  setPassword Steve new new", "/login a\nb"})
            if (!Secret.carries(s)) wrong.add("written down: " + s);
        for (String s : new String[] {"", "/", "/login", "/login ", "/register", "/list", "/loginx abc", "/logins reload", "/auth whitelist list", "/auth remove Steve", "/region flag", "/lp user", "/tell Steve /login abc", "login is easy", "hello"})
            if (Secret.carries(s)) wrong.add("forgotten for nothing: " + s);
        return wrong;
    }

    /** What nobody may do with the server's protection. */
    static List<String> shelters() {
        List<String> wrong = new ArrayList<>();
        Shelter s = new Shelter(true);
        s.joins(0, 0, 0); s.tick(50, 0, 0); s.tick(100, 200, 0);
        if (!s.safe()) wrong.add("put into jail right after the login, and open to harm");
        s.card(200, 0); s.tick(150, 210, 0);
        if (!s.safe()) wrong.add("carried by water behind the card, and open to harm");
        double x = 210; int ticks = 0;
        while (s.safe() && ticks < 1000) { x += ticks % 2 == 0 ? 15 : 5; s.tick(200 + 50L * ticks++, x, 0); }
        if (x > 320) wrong.add(String.format("a changed game gets %.0f blocks far without harm", x));
        s.card(x, 0);
        if (s.safe()) wrong.add("the card gives protection a second time");
        s.joins(0, 0, 0); s.card(0, 0); s.enters(1000, 0, 0); s.tick(2000, 4, 0);
        if (s.safe()) wrong.add("walks about after the card and is still safe");
        s.joins(0, 0, 0); s.acts(); s.enters(0, 0, 0); s.landed(0, 0, 0);
        if (s.safe()) wrong.add("has acted and is safe again");
        s.joins(0, 0, 0); s.watched(1000, 0, 0); s.card(0, 0); s.enters(2000, 0, 0); s.card(0, 0); s.tick(60_000, 0, 0);
        if (s.safe()) wrong.add("the card after the film comes twice");
        Shelter old = new Shelter(false);
        old.joins(0, 0, 0);
        if (old.safe()) wrong.add("an older game is safe before its card, and never says when that is over");
        old.card(0, 0); old.enters(0, 0, 0); old.tick(13_000, 0, 0);
        if (old.safe()) wrong.add("an older game is safe for longer than before");
        return wrong;
    }

    static void print(Login l, Seen s) {
        System.out.printf("%-60s %7.1f %7.1f %7.1f %7.1f %7.1f %7.1f %5.0f%% %6.2f  %s%n", l.name, s.loadingGone, s.cardAsks, s.clicked, s.begun, s.stands, s.over, s.landAtDown * 100, s.jump, s.wrong.isEmpty() ? "ok" : s.wrong.stream().distinct().toList());
    }
}
