package stu.edu.vn.improveyoureng.data.repository;

import java.util.List;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.AiWord;
import stu.edu.vn.improveyoureng.data.model.Vocabulary;

import static org.junit.Assert.*;

public final class NotebookEntriesTest {
    @Test public void publishedSavedWordWinsAcrossCaseAndWhitespace() {
        var official = new Vocabulary(1, 1, "Confident", "/ˈkɒn.fɪ.dənt/", "tự tin", "I am confident.", null);
        var duplicate = new AiWord(" confident\u00a0", "tự tin", "He is confident.", "Anh ấy tự tin.");
        var ai = new AiWord("reframe", "diễn đạt lại", "Try to reframe it.", "Thử diễn đạt lại.");
        var entries = NotebookEntries.merge(List.of(official), List.of(duplicate, ai));
        assertEquals(2, entries.size());
        assertSame(official, entries.get(0).official);
        assertSame(ai, entries.get(1).ai);
    }
}
