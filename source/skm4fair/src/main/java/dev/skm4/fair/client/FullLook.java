package dev.skm4.fair.client;

import dev.skm4.fair.Findings;
import dev.skm4.fair.SKM4Fair;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

/**
 * One full look, done in small steps so that the picture never stands still for it. Its slow part stays true until packs, tags,
 * shaders or the world change, so the same look can answer again together with a new quick one. Render thread only, except for what
 * is given to {@link #aside}.
 */
final class FullLook {
    /** @param run says whether it is finished; if not it is asked again in the next tick */
    private record Step(String part, BooleanSupplier run) {
    }

    /** What the slow parts find. Starts with what the quick look says about ground and ores, because they build on it. */
    final Findings.Look slow = new Findings.Look();
    /** How often the game had changed when this look began. */
    final int changes;
    private final Findings.Look first;
    private final Executor reader;
    private final Deque<Step> steps = new ArrayDeque<>();
    private Findings.Look quick;
    private CompletableFuture<Void> reading;
    private boolean atOnce;
    private long total;
    private long longest;

    FullLook(Findings.Look quick, int changes, Executor reader) {
        this.first = quick;
        this.quick = quick;
        this.changes = changes;
        this.reader = reader;
        slow.open.addAll(quick.open);
        slow.drawn.addAll(quick.drawn);
    }

    /** Something short that needs the render thread. If one step of a part breaks, the rest of that part is left out. */
    void step(String part, Runnable run) {
        steps.add(new Step(part, () -> {
            run.run();
            return true;
        }));
    }

    /** Something that only reads files. The steps after it wait, so nobody else touches {@link #slow} meanwhile. */
    void aside(String part, Runnable run) {
        steps.add(new Step(part, () -> {
            if (atOnce) {
                run.run();
                return true;
            }
            if (reading == null) {
                reading = CompletableFuture.runAsync(run, reader);
                return false;
            }
            if (!reading.isDone()) {
                return false;
            }
            CompletableFuture<Void> done = reading;
            reading = null;
            done.join();
            return true;
        }));
    }

    /** Is what the slow parts found, or are finding, still what they would find now? */
    boolean fits(Findings.Look now, int changesNow) {
        return changes == changesNow && slow.failed.isEmpty() && first.open.equals(now.open) && first.drawn.equals(now.drawn);
    }

    /** The newest quick look goes into the answer. */
    void refresh(Findings.Look now) {
        quick = now;
    }

    boolean done() {
        return steps.isEmpty();
    }

    /** Goes on for about this long. True when everything is done. */
    boolean work(long nanos) {
        long start = System.nanoTime();
        long spent = 0;
        while (!steps.isEmpty() && spent < nanos) {
            Step s = steps.peek();
            boolean[] finished = {true};
            if (!LookProbe.attempt(slow, s.part, () -> finished[0] = s.run.getAsBoolean())) {
                steps.removeIf(other -> other.part.equals(s.part));
            } else if (finished[0]) {
                steps.poll();
            } else {
                break;
            }
            spent = System.nanoTime() - start;
        }
        spent = System.nanoTime() - start;
        total += spent;
        longest = Math.max(longest, spent);
        if (steps.isEmpty()) {
            SKM4Fair.LOG.debug("[SKM4 fair play] Full look: {} ms, at most {} ms in one go", total / 1_000_000, longest / 1_000_000);
        }
        return steps.isEmpty();
    }

    /** Everything now, on this thread. */
    void workAtOnce() {
        atOnce = true;
        work(Long.MAX_VALUE);
    }

    /** A new one every time: whoever sends it adds to it. */
    Findings.Look result() {
        Findings.Look l = new Findings.Look();
        l.failed.addAll(quick.failed);
        l.failed.addAll(slow.failed);
        l.open = new ArrayList<>(slow.open);
        l.drawn = new ArrayList<>(quick.drawn);
        l.hollow = quick.hollow;
        l.sealed = quick.sealed;
        l.bare = new ArrayList<>(slow.bare);
        l.thick = new ArrayList<>(slow.thick);
        l.marks = new ArrayList<>(slow.marks);
        l.openFrom = new ArrayList<>(slow.openFrom);
        l.drawnFrom = new ArrayList<>(slow.drawnFrom);
        l.oresFrom = new ArrayList<>(slow.oresFrom);
        l.marksFrom = new ArrayList<>(slow.marksFrom);
        l.mark = quick.mark;
        return l;
    }
}
