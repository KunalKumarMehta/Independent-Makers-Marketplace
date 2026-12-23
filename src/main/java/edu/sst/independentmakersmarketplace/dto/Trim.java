package edu.sst.independentmakersmarketplace.dto;

import java.beans.PropertyEditor;
import java.beans.PropertyEditorSupport;
import java.util.List;

/**
 * Request DTOs trim their text when they are built, so validation and storage see the same value.
 * Unlike String.trim(), this also removes Unicode spaces, and it keeps a NUL so that {@link StorableText} rejects it.
 */
public final class Trim {

    private Trim() {
    }

    static String text(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end && isSpace(value.charAt(start))) {
            start++;
        }
        while (start < end && isSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isSpace(char c) {
        return Character.isSpaceChar(c) || (c <= ' ' && c != 0);
    }

    /** Trims a request parameter in the same way. */
    public static PropertyEditor editor() {
        return new PropertyEditorSupport() {
            @Override
            public void setAsText(String value) {
                setValue(text(value));
            }
        };
    }

    static List<String> all(List<String> values) {
        return values == null ? null : values.stream().map(Trim::text).toList();
    }
}
