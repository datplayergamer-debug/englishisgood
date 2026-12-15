package stu.edu.vn.improveyoureng.ui.story;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import stu.edu.vn.improveyoureng.data.model.Story;
import static org.junit.Assert.assertEquals;

public class StoryExerciseViewModelTest {
    @Test public void keepsAnswersByIdAndRendersTypedTextLiterally() {
        var first = new Story.Blank(91, 1);
        var second = new Story.Blank(37, 2);
        var exercise = new Story.Exercise("A {{1}} and {{2}}.", Arrays.asList(first, second), Collections.emptyList());
        var model = new StoryExerciseViewModel();
        model.answer(first, "$1");
        model.answer(second, "a\\b");
        assertEquals("A (1) $1 and (2) a\\b.", model.passage(exercise));
        model.answer(second, "");
        assertEquals("$1", model.answer(first));
        assertEquals("A (1) $1 and (2) ____.", model.passage(exercise));
    }
}
