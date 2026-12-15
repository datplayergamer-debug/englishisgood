package stu.edu.vn.improveyoureng.ui.ai;

import java.util.regex.Pattern;
import stu.edu.vn.improveyoureng.data.model.AiWord;

final class AiInput {
    private static final Pattern WORD = Pattern.compile("[A-Za-z]+(?:[-'’][A-Za-z]+)*");

    private AiInput() {}

    static boolean validWord(String input) {
        String word = AiWord.trim(input);
        return word.length() <= 50 && WORD.matcher(word).matches();
    }

    static boolean validSentence(String input) {
        String sentence = AiWord.trim(input);
        return !sentence.isEmpty() && sentence.codePointCount(0, sentence.length()) <= 300;
    }

    static int waitSeconds(long deadline, long now) {
        long remaining = deadline - now;
        return remaining <= 0 ? 0 : (int) ((remaining + 999) / 1000);
    }
}
