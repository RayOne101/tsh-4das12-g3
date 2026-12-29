package tn.esprit.tsh.transport.controller;

import java.util.stream.IntStream;

final class TransportText {

    static final String WHITESPACE_CHARACTERS = IntStream.rangeClosed(Character.MIN_VALUE, Character.MAX_VALUE)
            .filter(TransportText::isWhitespace)
            .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
            .toString();

    private TransportText() {}

    static String stripWhitespace(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isWhitespace(value.charAt(start))) {
            start++;
        }
        while (end > start && isWhitespace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    static boolean isBlank(String value) {
        return value == null || value.chars().allMatch(TransportText::isWhitespace);
    }

    private static boolean isWhitespace(int character) {
        // U+0085 (NEXT LINE) is neither Java whitespace nor a space character.
        return Character.isWhitespace(character) || Character.isSpaceChar(character) || character == '\u0085';
    }
}
