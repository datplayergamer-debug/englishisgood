package stu.edu.vn.englishbackend.ai;

import java.util.Locale;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

public final class AiInput {
    private static final Pattern ENGLISH_WORD = Pattern.compile("[A-Za-z]+(?:[-'’][A-Za-z]+)*");

    private AiInput() {}

    public static String word(String value) {
        String word = trim(value);
        if (word.length() > 50 || !ENGLISH_WORD.matcher(word).matches()) {
            throw AiFailure.invalidInput("Nhập một từ tiếng Anh tối đa 50 ký tự.");
        }
        return word;
    }

    public static String normalizedWord(String word) {
        return word.toLowerCase(Locale.ROOT);
    }

    static String sentence(String value) {
        String sentence = trim(value);
        if (sentence.isEmpty() || sentence.codePointCount(0, sentence.length()) > 300) {
            throw AiFailure.invalidInput("Nhập câu từ 1 đến 300 ký tự.");
        }
        return sentence;
    }

    public static String trim(String value) {
        if (value == null) return "";
        int start = 0;
        int end = value.length();
        while (start < end && whitespace(value.codePointAt(start))) {
            start += Character.charCount(value.codePointAt(start));
        }
        while (end > start && whitespace(value.codePointBefore(end))) {
            end -= Character.charCount(value.codePointBefore(end));
        }
        return value.substring(start, end);
    }

    public static String text(JsonNode payload, String field) {
        JsonNode value = payload.path(field);
        return value.isString() ? value.asString() : null;
    }

    private static boolean whitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || codePoint == 0x85;
    }
}
