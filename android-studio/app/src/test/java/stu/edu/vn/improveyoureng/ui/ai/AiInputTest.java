package stu.edu.vn.improveyoureng.ui.ai;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AiInputTest {
    @Test public void validatesEnglishWordAndTrimmedLength() {
        assertTrue(AiInput.validWord("\u00a0" + "a".repeat(50) + "\u0085"));
        assertTrue(AiInput.validWord("  don’t  "));
        assertFalse(AiInput.validWord("a".repeat(51)));
        assertFalse(AiInput.validWord("two words"));
        assertFalse(AiInput.validWord("  "));
    }

    @Test public void countsUnicodeCodePointsInSentence() {
        assertTrue(AiInput.validSentence("  " + "😀".repeat(300) + "  "));
        assertFalse(AiInput.validSentence("😀".repeat(301)));
        assertFalse(AiInput.validSentence("\u00a0"));
    }

    @Test public void countdownRoundsUpAndStopsAtDeadline() {
        assertEquals(2, AiInput.waitSeconds(3001, 2000));
        assertEquals(1, AiInput.waitSeconds(3000, 2999));
        assertEquals(0, AiInput.waitSeconds(3000, 3000));
        assertEquals(0, AiInput.waitSeconds(3000, 4500));
    }
}
