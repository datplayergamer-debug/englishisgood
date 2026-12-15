package stu.edu.vn.improveyoureng.ui.daily;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

public class StudyTimeTrackerTest {
    private long now;
    private final List<UUID> sessions = new ArrayList<>();
    private final List<Long> signals = new ArrayList<>();
    private final StudyTimeTracker tracker = new StudyTimeTracker(() -> now, new StudyTimeTracker.Sink() {
        @Override public void start(long owner, UUID id) { sessions.add(id); }
        @Override public void heartbeat(long owner, UUID id, long sequence) {
            assertEquals(sessions.get(sessions.size() - 1), id);
            signals.add(sequence);
        }
    });

    @Test public void requiresInputAndStopsAtSixtySeconds() {
        tracker.resume(1, "quiz");
        tick(10_000, 1);
        assertTrue(sessions.isEmpty());
        tracker.interaction(1);
        tick(24_999, 1);
        assertTrue(signals.isEmpty());
        tick(25_000, 1);
        tick(40_000, 1);
        tick(55_000, 1);
        tick(70_000, 1);
        assertEquals(java.util.Arrays.asList(1L, 2L, 3L), signals);
        tracker.interaction(1);
        assertEquals(2, sessions.size());
        assertNotEquals(sessions.get(0), sessions.get(1));
    }

    @Test public void sameFlowHandoffKeepsSessionButBackgroundAndAccountChangeClearIt() {
        tracker.resume(1, "story:1");
        tracker.interaction(1);
        tick(14_900, 1);
        tracker.pause();
        tick(15_000, 1);
        assertTrue(signals.isEmpty());
        tracker.resume(1, "story:1");
        tracker.interaction(1);
        tick(15_001, 1);
        assertEquals(1, sessions.size());
        assertEquals(java.util.Collections.singletonList(1L), signals);
        tracker.pause();
        tracker.stop();
        tracker.resume(1, "story:1");
        tracker.interaction(1);
        assertEquals(2, sessions.size());
        tracker.resume(2, "story:1");
        tracker.interaction(1);
        tick(31_000, 2);
        assertEquals(2, sessions.size());
        tracker.resume(2, "story:1");
        tracker.interaction(2);
        assertEquals(3, sessions.size());
        tick(46_000, 2);
        assertEquals(java.util.Arrays.asList(1L, 1L), signals);
    }

    private void tick(long time, long owner) {
        now = time;
        tracker.tick(owner);
    }
}
