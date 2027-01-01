package app.reminders;

/** The outer spaces of text a user typed: the one rule for reminder text and email. Never used on a password. */
final class Spaces {
    /**
     * Without outer spaces; "" when not sent. Spaces include the no-break ones, which String.strip keeps. This removes
     * at least what btrim in the reminders table's CHECK removes, so a title that passes here passes there.
     */
    static String strip(String text) {
        if (text == null) {
            return "";
        }
        int start = 0;
        int end = text.length();
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private Spaces() {}
}
