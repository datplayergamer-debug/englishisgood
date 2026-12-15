package stu.edu.vn.improveyoureng.ui.daily;

import java.util.UUID;
import java.util.function.LongSupplier;

/** Main-thread state machine driven by monotonic Android time. */
public final class StudyTimeTracker {
    private static final long PERIOD = 15_000;
    private static final long IDLE = 60_000;
    private static final long HANDOFF = 700;

    public interface Sink {
        default void pause() {}
        void start(long owner, UUID session);
        void heartbeat(long owner, UUID session, long sequence);
    }

    private final LongSupplier time;
    private final Sink sink;
    private long owner;
    private UUID session;
    private long lastInput, nextSignal, pausedAt, sequence;
    private String flow;
    private boolean resumed;

    public StudyTimeTracker(LongSupplier time, Sink sink) {
        this.time = time;
        this.sink = sink;
    }

    public void resume(long account, String nextFlow) {
        long now = time.getAsLong();
        if (account <= 0 || nextFlow == null || owner != account || !nextFlow.equals(flow)
                || (!resumed && now - pausedAt >= HANDOFF)) stop();
        if (account <= 0 || nextFlow == null) return;
        owner = account;
        flow = nextFlow;
        resumed = true;
        expire(now);
    }

    public void pause() {
        if (resumed) pausedAt = time.getAsLong();
        resumed = false;
        sink.pause();
    }

    public void interaction(long account) {
        if (!resumed || account != owner) return;
        long now = time.getAsLong();
        expire(now);
        lastInput = now;
        if (session == null) {
            session = UUID.randomUUID();
            sequence = 0;
            nextSignal = now + PERIOD;
            sink.start(owner, session);
        }
    }

    public void tick(long account) {
        long now = time.getAsLong();
        if (account != owner || (!resumed && now - pausedAt >= HANDOFF)) {
            stop();
            return;
        }
        expire(now);
        if (resumed && session != null && now >= nextSignal) {
            nextSignal = now + PERIOD;
            sink.heartbeat(owner, session, ++sequence);
        }
    }

    public void stop() {
        resumed = false;
        sink.pause();
        session = null;
        flow = null;
        owner = 0;
    }

    private void expire(long now) {
        if (session != null && now - lastInput >= IDLE) session = null;
    }
}
