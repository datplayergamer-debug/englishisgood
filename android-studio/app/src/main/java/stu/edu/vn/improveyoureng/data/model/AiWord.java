package stu.edu.vn.improveyoureng.data.model;

import java.io.Serializable;
import java.util.Locale;

public final class AiWord implements Serializable {
    private static final long serialVersionUID = 1L;

    public final String word;
    public final String meaningVi;
    public final String exampleEn;
    public final String exampleVi;

    public AiWord(String word, String meaningVi, String exampleEn, String exampleVi) {
        this.word = word;
        this.meaningVi = meaningVi;
        this.exampleEn = exampleEn;
        this.exampleVi = exampleVi;
    }

    public static String key(String word) {
        return trim(word).toLowerCase(Locale.ROOT);
    }

    public static String trim(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && whitespace(text.charAt(start))) start++;
        while (end > start && whitespace(text.charAt(end - 1))) end--;
        return text.substring(start, end);
    }

    private static boolean whitespace(char value) {
        return Character.isWhitespace(value) || Character.isSpaceChar(value) || value == 0x85;
    }
}
