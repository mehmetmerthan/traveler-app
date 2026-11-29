package com.gezgin.common.text;

import java.text.Normalizer;

/**
 * Case- and accent-insensitive text for searching, including the Turkish letters. The folded form is lower case ASCII
 * for Latin text: the four letters I, dotted capital I, dotless i and i all become {@code i}; the letters with
 * s-cedilla, g-breve, u-umlaut, o-umlaut and c-cedilla become {@code s g u o c}; other combining accents are dropped.
 * Stored search columns and query text go through the same function.
 */
public final class TextFolding {

    private TextFolding() {}

    /** The folded form of the text, trimmed, inner whitespace collapsed to one space. Null becomes the empty string. */
    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder mapped = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case 'İ', 'I', 'ı' -> mapped.append('i');
                case 'ß' -> mapped.append("ss");
                case 'ø', 'Ø' -> mapped.append('o');
                case 'đ', 'Đ' -> mapped.append('d');
                case 'ł', 'Ł' -> mapped.append('l');
                default -> mapped.append(c);
            }
        }
        String decomposed = Normalizer.normalize(mapped, Normalizer.Form.NFD);
        StringBuilder out = new StringBuilder(decomposed.length());
        boolean pendingSpace = false;
        for (int i = 0; i < decomposed.length(); i++) {
            char c = decomposed.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) {
                continue;
            }
            if (Character.isWhitespace(c)) {
                pendingSpace = out.length() > 0;
                continue;
            }
            if (pendingSpace) {
                out.append(' ');
                pendingSpace = false;
            }
            out.append(Character.toLowerCase(c));
        }
        return out.toString();
    }

    /** Escapes the LIKE wildcards and the escape character so folded text can be a literal inside a LIKE pattern. */
    public static String escapeLike(String folded) {
        return folded.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
