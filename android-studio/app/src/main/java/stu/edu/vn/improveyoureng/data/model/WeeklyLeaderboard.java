package stu.edu.vn.improveyoureng.data.model;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

public final class WeeklyLeaderboard {
    public final LocalDate start;
    public final LocalDate endExclusive;
    public final List<Entry> entries;
    public final long myPoints;
    public final Long myRank;

    public WeeklyLeaderboard(LocalDate start, LocalDate endExclusive, List<Entry> entries,
                             long myPoints, Long myRank) {
        this.start = start;
        this.endExclusive = endExclusive;
        this.entries = Collections.unmodifiableList(entries);
        this.myPoints = myPoints;
        this.myRank = myRank;
    }

    public static final class Entry {
        public final String name;
        public final long points;
        public final long rank;

        public Entry(String name, long points, long rank) {
            this.name = name;
            this.points = points;
            this.rank = rank;
        }
    }
}
