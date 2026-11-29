package com.muzlove.backend;

import java.util.Locale;
import java.util.Random;

public final class UsernamePolicy {

    public static final int MIN = 3;
    public static final int MAX = 20;
    public static final int NAME_MAX = 30;

    public static final String ERROR =
            "Имя пользователя: 3–20 латинских букв, цифр, _ или .";

    // Russian transliteration table: а..я
    private static final String[] RU = {
            "a", "b", "v", "g", "d", "e", "zh", "z",
            "i", "y", "k", "l", "m", "n", "o", "p",
            "r", "s", "t", "u", "f", "kh", "ts", "ch",
            "sh", "shch", "", "y", "", "e", "yu", "ya"
    };

    private UsernamePolicy() {}

    /**
     * Removes whitespace and leading @ symbols.
     * Converts the result to lowercase.
     */
    public static String normalize(CharSequence raw) {

        if (raw == null) return "";

        StringBuilder b = new StringBuilder(raw.length());

        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);

            if (!Character.isWhitespace(c)
                    && !Character.isSpaceChar(c)) {
                b.append(c);
            }
        }

        int start = 0;

        while (start < b.length() && b.charAt(start) == '@') {
            start++;
        }

        return b.substring(start).toLowerCase(Locale.ROOT);
    }

    /**
     * Checks username:
     * 3-20 characters, a-z, 0-9, underscore and dot.
     */
    public static boolean isValid(String s) {

        if (s == null || s.length() < MIN || s.length() > MAX) {
            return false;
        }

        for (int i = 0; i < s.length(); i++) {
            if (!allowed(s.charAt(i))) {
                return false;
            }
        }

        return true;
    }

    /**
     * Returns normalized username or null if invalid.
     */
    public static String parse(CharSequence raw) {

        String normalized = normalize(raw);

        return isValid(normalized) ? normalized : null;
    }

    /**
     * Generates username from profile name.
     * Supports Russian and Ukrainian letters.
     */
    public static String fromName(String name, Random random) {

        StringBuilder b = new StringBuilder();

        if (name != null) {

            String s = name.toLowerCase(Locale.ROOT);

            for (int i = 0; i < s.length(); i++) {

                char c = s.charAt(i);

                if (c >= '\u0430' && c <= '\u044f') {
                    b.append(RU[c - '\u0430']);

                } else if (c == '\u0451' || c == '\u0454') {
                    b.append('e');

                } else if (c == '\u0456' || c == '\u0457') {
                    b.append('i');

                } else if (c == '\u0491') {
                    b.append('g');

                } else if (allowed(c)) {
                    b.append(c);
                }
            }
        }

        String result = trimDots(b.toString());

        if (result.length() > MAX) {
            result = trimDots(result.substring(0, MAX));
        }

        if (result.length() >= MIN) {
            return result;
        }

        return "user" + String.format(
                Locale.US,
                "%04d",
                random.nextInt(10000)
        );
    }

    /**
     * Cleans profile name:
     * removes surrounding whitespace and limits length to 30.
     */
    public static String cleanName(CharSequence raw) {

        if (raw == null) return "";

        int from = 0;
        int to = raw.length();

        while (from < to && isBlank(raw.charAt(from))) {
            from++;
        }

        while (to > from && isBlank(raw.charAt(to - 1))) {
            to--;
        }

        if (to - from > NAME_MAX) {

            to = from + NAME_MAX;

            if (Character.isHighSurrogate(raw.charAt(to - 1))) {
                to--;
            }

            while (to > from && isBlank(raw.charAt(to - 1))) {
                to--;
            }
        }

        return raw.subSequence(from, to).toString();
    }

    /**
     * Returns uppercase initial for profile avatar.
     */
    public static String initial(String name) {

        if (name == null || name.trim().isEmpty()) {
            return "M";
        }

        String s = name.trim();

        return new String(
                Character.toChars(s.codePointAt(0))
        ).toUpperCase(Locale.ROOT);
    }

    private static boolean allowed(char c) {

        return (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || c == '_'
                || c == '.';
    }

    private static boolean isBlank(char c) {

        return Character.isWhitespace(c)
                || Character.isSpaceChar(c);
    }

    private static String trimDots(String s) {

        int a = 0;
        int b = s.length();

        while (a < b && s.charAt(a) == '.') {
            a++;
        }

        while (b > a && s.charAt(b - 1) == '.') {
            b--;
        }

        return s.substring(a, b);
    }
}
